# 架構總覽

本文件記錄這次全面架構重寫（`git log` 可見 `Phase 0`–`Phase 9` 共 10 個階段的 commit）
建立的分層慣例與設計決策，供之後新增功能時依循，也做為重寫過程的架構決策記錄。

## 後端分層慣例

每個 Django app（`backend/apps/<app>/`）依下列慣例分層：

| 檔案 | 職責 |
| --- | --- |
| `models.py` | 純持久化：欄位、`Meta` 約束（`CheckConstraint`/`UniqueConstraint`/索引）、單列衍生屬性（如 `PunchRecord.effective_at`）。不含跨模型協調邏輯。 |
| `selectors.py` | 讀取端：簽章一律是 `(user_or_employee, as_of=None, **filters) -> QuerySet`，不做任何寫入。角色/資料範圍過濾邏輯（`accounts/selectors.py`）是其他所有 app 讀取端的共同基礎。 |
| `services.py` | 寫入端：跨模型、需要稽核紀錄、需要呼叫 `Approvable` 回呼的狀態異動邏輯。Serializer/View 呼叫 `services.py`；`services.py` 不 import serializers/views。 |
| `validators.py` | 同一條規則要在 serializer（給前端即時 400）與 service（完整性防線）兩處執行時，共用同一個函式（見 `attendance` 的補打卡 ADD/MODIFY 驗證）。 |
| `serializers.py` | 只管 I/O 形狀：查詢呼叫 selectors、寫入呼叫 services/validators，不內嵌商業運算。 |
| `views.py` | 薄：`get_queryset()` 透過 `apps.common.viewsets.ScopedModelViewSet` 委派給 selector，寫入委派給 services.py。 |
| `tasks.py` | Celery 任務包裝 services.py 函式（`common`、`leave` 使用）。 |
| `admin.py` | 薄 Admin：任何狀態異動都呼叫對應的 services.py 函式或依賴 `AuditedAdminMixin`，確保 Admin 與 API 行為不分岔。 |

### 共用元件（`apps/common/`）

- **`protocols.Approvable`**：簽核引擎操作的目標物件（`LeaveRequest`、`OvertimeRequest`、
  `PunchCorrectionRequest`）必須滿足的 `typing.Protocol`（`employee`、`on_approved`、
  `on_rejected`、`approval_summary`、`approval_levels_required`）。`apps.approvals.services`
  在建立/推進簽核流程時會 `assert isinstance(target, Approvable)`。
- **`viewsets.ScopedModelViewSet` / `ScopedReadOnlyModelViewSet`**：把「必須通過身分驗證」
  與「queryset 必須經過角色/資料範圍過濾」綁進同一個基底類別，子類別只需要設定
  `scope_selector = staticmethod(...)`。
- **`audit.record_audit_event`**：稽核紀錄的單一寫入入口，Django Admin
  （`AuditedAdminMixin`）與各 app 的 `services.py` 都呼叫這一個函式。
- **`blind_index.compute_blind_index`**：為 Fernet 加密欄位（密文非確定性、無法直接做唯一性
  約束）提供確定性的 HMAC 盲索引，`Employee.national_id_index` 即為此用途。
- **`exceptions.DomainValidationError`**：跨 app 邊界拋出的業務規則例外基底類別
  （`LocationScopeError`、`InsufficientLeaveBalance` 皆繼承自此），讓
  `apps.approvals.views` 能統一轉換成 DRF `ValidationError`，不需要認識每個可簽核類型
  各自的例外類別。
- **`pagination.StandardPageNumberPagination` / `throttling.ScopedRateThrottle`**：
  明確的共用分頁類別；節流刻意窄範圍套用在登入端點與報表批量匯出端點
  （`throttle_scope="auth-token"` / `"data-export"`），一般讀取端點不受影響
  ——django-axes 已在認證層涵蓋登入端點的暴力破解防護。

### 簽核引擎（`apps/approvals/`）

`apps.approvals.services.start_approval_flow` 依 `target.approval_levels_required`
解析升級鏈（`resolvers.resolve_escalation_chain`：從員工部門沿 `Department.parent`
向上走訪，每層代理人規則不變），只建立第一步；`advance_approval_flow` 依序推進，
核准未達最後一層時建立下一步、`ApprovalFlow` 維持 `PENDING`，只有最後一層核准
（或任何一層駁回）才真正呼叫 `target.on_approved()`/`on_rejected()`。整段包在
`transaction.atomic()` 內，避免 `on_approved()` 拋出業務規則例外時留下「步驟已核准、
實際申請仍卡在審核中」的不一致狀態。

## Celery 排程

`config/celery.py` 只負責建立 app、`autodiscover_tasks()` 找到各 app 的 `tasks.py`；
排程本身定義在 `config/settings/base.py` 的 `CELERY_BEAT_SCHEDULE`：

- `common.purge_expired_records`（每日 03:00）——依 `RETENTION_PUNCH_RECORD_YEARS`/
  `RETENTION_AUDIT_LOG_YEARS` 清除逾期紀錄。
- `leave.sync_annual_leave_balances`（每日 02:00）——依到職週年制補齊特休餘額。

`rotate_encryption_key` 刻意不排程，金鑰輪替需要人工協調（先備份、切換金鑰、確認
所有服務實例重啟後才能移除舊金鑰），不適合無人值守自動執行。

## 前端模組慣例

`frontend/src/` 依功能模組（`modules/{auth,attendance,leave,approvals,reports,privacy}/`）
組織，每個模組視需要包含 `api.js`（該模組的 API 呼叫）、`routes.js`（該模組擁有的路由，
`router/index.js` 組裝各模組的 `routes.js`，對齊後端 `config/urls.py` 用 `include()`
組合各 app 路由的模式）、`store.js`（僅在狀態真的需要跨元件/路由共享時才建立，例如
`auth`；多數模組沒有自己的 store）、`views/`、`components/`。跨模組的頁面組合
（`RequestsView.vue` 同時用到 leave/attendance/privacy 三個模組的元件）放在頂層
`src/views/`。

`shared/` 放與具體業務模組無關的共用元件：

- `api/client.js` 是唯一的 axios 實例，攔截器透過 `configureAuthHooks()`
  向外部（`modules/auth/store.js`）要 token 存取方式，而不是直接讀 `localStorage`
  ——`localStorage` 只用於頁面重整後還原 token，執行期間的讀取一律透過 Pinia store
  的 reactive state，避免兩份互相靠慣例手動同步的來源。
- `composables/useApiError.js`、`useAsyncResource.js`：錯誤訊息萃取、loading/error/
  data 三態包裝。
- `components/ReportPanel.vue`（位於 `modules/reports/`）：泛型報表面板，取代三份
  近乎複製貼上的報表元件，欄位支援 `format(value, row)` 函式處理需要合併多個欄位
  的顯示（例如「起訖時間」）。

## 部署注意事項

現有 `docker-compose.yml` 只涵蓋本地開發（`db`/`backend`/`frontend`/`redis`/`worker`/
`beat`）。這個 repo 目前沒有任何雲端部署設定（Terraform、Cloud Run manifest 等）
——若之後要部署到 GCP，需要注意：

- `backend`/`frontend` 是無狀態的請求驅動服務，適合 Cloud Run。
- `worker`（`celery -A config worker`）與 `beat`（`celery -A config beat`）是
  長駐程序，**不適合直接部署成標準 Cloud Run service**（會被平台在無請求時終止）；
  需要用 Cloud Run Jobs（搭配 Cloud Scheduler 觸發 beat 排程的任務）或改到 GKE/Compute
  Engine 之類支援長駐程序的平台。
- `redis` 建議改用 Memorystore for Redis，而非在 Cloud Run/GKE 內自架。
- 新增的 `BLIND_INDEX_KEY` 環境變數需要和既有的 `FIELD_ENCRYPTION_KEY` 一樣納入
  Secret Manager 管理；兩者輪替時機/流程不同（見 `apps/common/blind_index.py`
  docstring），不要共用同一把金鑰。

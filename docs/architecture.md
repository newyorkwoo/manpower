# 架構總覽

本文件記錄從 Python/Django 全面重寫成 Java/Spring Boot 的架構決策，以及同一輪重寫
一併完成的前端法式視覺改版與高併發打卡優化。`git log` 可見完整的階段性 commit
（後端 B0–B9、前端 F0–F8、最終收尾）。

## 為什麼重寫成 Java

三個並行目標：（1）後台改用 Java Spring Boot；（2）前端視覺全面改成法式精緻風格
（不是翻譯成法文，畫面文字仍是繁體中文，只是視覺調性）；（3）上下班時段
100+ 人同時打卡的高併發優化，直接設計進新後端，不是先在舊系統上急救。

Postgres+PostGIS 資料庫本身原樣保留（只是換了語言操作它），底層 schema 設計已經
正確（完整約束、索引），沒有理由砍掉重練。

## 後端分層慣例

每個 Spring Boot 套件（`backend/src/main/java/com/manpower/<module>/`）依下列慣例分層，
對應舊 Django 版的分層概念：

| 套件 | 對應 Django 慣例 | 職責 |
| --- | --- | --- |
| `entity/` | `models.py` | JPA `@Entity`，`UuidEntity`/`TimestampedEntity`/`EffectiveDateEntity` 三層 `@MappedSuperclass` 提供共用欄位。 |
| `repository/` | `selectors.py` | Spring Data `JpaRepository` + `JpaSpecificationExecutor`，角色/範圍過濾用組合 `Specification`（`EmployeeVisibilityService.visibleTo`），而非在每個 repository 各自手刻。 |
| `service/` | `services.py` | 寫入邏輯、跨 entity 協調、稽核紀錄、`Approvable` 目標的簽核回呼。`@Transactional` 邊界對齊原本 `transaction.atomic()` 的範圍。 |
| `dto/` | `serializers.py` | Java `record`，只管 I/O 形狀；MapStruct 未使用，映射寫在對應 service 的 `toResponse()` 方法裡（多數只有個位數欄位，手寫比引入 mapper 框架更直接）。 |
| `web/` | `views.py` | 薄 `@RestController`，委派給 service/repository。 |
| 無對應 | `admin.py` | Java 沒有 Django Admin 這種免費 CRUD 後台，`Holiday`/`DataSubjectRequest`/`LeaveBalance`/`RoleAssignment`/`AuditLog` 這批操作改成明確的 Admin REST API（`RoleGuard.requireAdmin()` 守門）+ 前端 `modules/admin/` 管理頁面（Phase F7）。 |

### 共用元件（`common/`）

- **`approval.ApprovalTargetHandler`**：簽核引擎依賴反轉的介面。`approvals` 套件比
  `leave`/`attendance` 先建置，為了不讓 approvals 依賴尚不存在的 leave/attendance
  型別，approvals 只依賴這個介面 + `ApprovalTargetType` 列舉，leave/attendance
  各自把自己的 handler 註冊成 Spring bean，approvals 用
  `List<ApprovalTargetHandler>` 建構子注入自動收集。
- **`crypto.EncryptedStringConverter`**：AES-256-GCM 欄位加密（`@Convert` 明確套用，
  非 `autoApply`），取代 Django 版手刻的 Fernet（AES-CBC+HMAC）。**注意**：只有
  `null` 是安全的「無值」表示；空字串 `""` 不是合法密文，直接寫入資料庫繞過
  converter 會在讀取時丟 `ArrayIndexOutOfBoundsException`（見
  `AesGcmCodec.decrypt`）——這在種子資料/手動 SQL 寫入時特別容易誤踩。
- **`crypto.BlindIndexService`**：HMAC-SHA256 盲索引，供加密欄位（`national_id`）的
  唯一性檢查用，邏輯與 Django 版一致。
- **`audit.AuditService`**：稽核紀錄的單一寫入入口。目標型別用明確的
  `(targetType, targetId)` 鬆散配對（無 FK 約束，故意的，讓稽核紀錄在目標列被刪除後
  仍存活），不是硬幹 Django `GenericForeignKey` 的通用多型框架。
- **`exception.GlobalExceptionHandler`**：`@RestControllerAdvice`，把
  `DomainValidationException`/`ResourceNotFoundException`/`MethodArgumentNotValidException`/
  `AccessDeniedException` 統一轉換成 RFC 7807 `ProblemDetail`
  （`application/problem+json`），取代 DRF 的 `{"detail": "..."}`。

### `open-in-view: false` 與交易邊界（重要）

`application.yml` 明確設定 `spring.jpa.open-in-view: false`，避免 OSIV
（Open Session In View）反樣式。這代表**每個 repository 呼叫的 Hibernate session
在該次呼叫結束時就關閉**，除非呼叫方法自己標了 `@Transactional`。

任何會員透過 lazy `@ManyToOne` 關聯讀取欄位（例如 `employee.getDepartment().getName()`、
`punchRecord.getEmployee().getName()`）的 controller/service 方法，如果缺少交易邊界，
會在真實請求（非測試）中丟出 `LazyInitializationException`。**這在本輪重寫的最終
整合測試階段真正炸過一次**：15 個端點都有這個問題，因為所有整合測試都是 class 級
`@Transactional`（測試自己的 rollback-only 交易讓 session 全程不關閉），完美遮蔽了
問題，直到用真瀏覽器打一個真正獨立的 HTTP request 才第一次顯形。修法統一是在
「查詢＋欄位遍歷實際發生的那一層」（可能是 controller，也可能是更適合的 service
方法）補上 `@Transactional(readOnly = true)`（寫入端點補一般 `@Transactional`）。
`OpenInViewLazyLoadingRegressionTest` 刻意不用 `@Transactional`，專門防這類 bug
未來被又一次靜默遮蔽地重新引入——**新增任何回傳 DTO 時如果遍歷了關聯物件的非 id
欄位，先確認呼叫路徑上有交易邊界，並在非 `@Transactional` 的測試裡驗證過。**

### 簽核引擎（`approvals/`）

`ApprovalFlow` 用三個 nullable UUID 外鍵（`leave_request_id`/`overtime_request_id`/
`punch_correction_request_id`）+ XOR check constraint 表示「指向哪一種申請」，取代
Django `GenericForeignKey`——這個模式本專案在 `RoleAssignment`/`PunchCorrectionRequest`
已經用過，比引入通用多型關聯框架更一致。`EscalationResolver` 沿著
`Employee.department` → `Department.parent` 向上走訪，每層用
`Department.manager`（一個 `Employee` FK，不是 `RoleAssignment`）解析出該層的
簽核人；`ApprovalService.advanceApprovalFlow` 依序推進，整段包在 `@Transactional`
內，防止 `onApproved()` 拋出業務例外時留下「步驟已核准、實際申請仍卡在審核中」的
不一致狀態。

### 高併發打卡設計（`attendance/`）

對應「100+ 人同時上下班打卡」的需求，`PunchService.submitPunch` 的具體設計：

- **HikariCP** 連線池（`maximum-pool-size` 可調環境變數，預設 20，低於 Postgres
  `max_connections` 給安全餘裕）+ **Tomcat** 執行緒池（`server.tomcat.threads.max`，
  預設 200）。
- **Caffeine 本地快取**（`authorized-locations`/`location-fences`，20 秒 TTL）蓋掉
  地點授權/圍籬幾何這種近乎靜態的讀取；寫入時明確 `@CacheEvict`。多副本間有一個
  TTL 內的最終一致性窗口，這是刻意的權衡，寫在 `GeofencingService` 的 javadoc 裡。
- **Postgres advisory lock**（`pg_advisory_xact_lock(hashtext(employee_id))`）序列化
  同一員工的裝置綁定併發嘗試，修正原本 check-count-then-create 的 race condition；
  不同員工互不阻塞。
- 窄範圍 `@Transactional`：只包地點驗證＋裝置解析＋寫入，不包前面純運算的判斷。
- `HighConcurrencyPunchTest`：150 個獨立帳號/裝置/地點授權，用 `CountDownLatch`
  三重屏障讓所有執行緒真正在同一瞬間送出 `POST /api/punch`，量測 p95/max 延遲
  （目前基準：150/150 成功，p95=516ms，max=523ms），作為這項優化的具體證據。

### 排程（`common.scheduling`）

`@Scheduled` + **ShedLock**（Redis 鎖）取代 Celery worker/beat 兩個常駐容器：
排程邏輯內建在 backend app 本身裡，ShedLock 保證多副本水平擴展時同一時間只有一個
副本真的執行對應任務。`rotate_encryption_key` 沿用 Django 版的決定，刻意不排程，
改成 Spring Boot CLI runner（`--spring.profiles.active=rotate-key`）供人工手動執行。

## 前端

### 法式精緻設計語彙（`frontend/src/style.css`、Phase F0）

象牙白背景、香檳金主色、酒紅警示、鼠尾草綠成功色，取代舊版熱帶橘桃青綠漸層；
細邊框＋低調柔和陰影取代粗陰影；4–6px 小圓角取代 16px 圓角/pill 形狀；標題用
Playfair Display 襯線字（`public/fonts/` 自架，僅 Latin/Latin-ext 子集），中文交給
系統內建 CJK 字型（PingFang TC/Microsoft JhengHei/Noto Sans CJK）——刻意不自架完整
CJK 字型檔（單一字重未壓縮版本可達 10–16MB，會讓 Capacitor 行動版 bundle 暴增）。
所有共用元件（`StatusBadge`/`ExportCsvButton`/`DataTable`/`.btn`/`.card`/`table`）
都吃這份全域 token，換色票會自動連動整個 app 觀感。

### 模組慣例

`frontend/src/modules/{auth,attendance,leave,approvals,reports,privacy,admin}/`，
每個模組視需要包含 `api.js`、`routes.js`、`store.js`（僅 `auth` 有，多數模組沒有
自己的 store）、`views/`、`components/`。跨模組頁面組合（`RequestsView.vue`）放在
頂層 `src/views/`。`modules/admin/` 是 F7 新增，取代 Django Admin 的五項能力
（假日設定、個資請求核決、假別餘額調整、角色權限管理、稽核紀錄查閱）。

### API 串接：camelCase + Spring Data 分頁形狀

後端 API 是重新設計過的，不是相容橋接：欄位一律 camelCase，分頁端點回傳 Spring
Data `Page` 形狀（`content`/`totalElements`/`totalPages`，不是 DRF 的
`count`/`next`/`previous`/`results`）；但要留意**不是每個列表端點都分頁**——
`/api/my-locations`、`/api/legal-entities`、`/api/departments`、
`/api/data-subject-requests`、`/api/approval-steps`、`/api/leave-types`、
`/api/leave-balances`、`/api/role-assignments` 都回傳未分頁的純陣列（因為對應的
清單本來就短，或是像報表那樣直接回一整批），呼叫端要讀 `response.data` 而非
`response.data.content`。錯誤格式是 RFC 7807 `ProblemDetail`（`detail`/`title`/
`status` 欄位），`shared/composables/useApiError.js` 讀 `error.response.data.detail`
剛好與 DRF 舊格式的欄位名一致，未修改。

### 錯誤邊界

`router/index.js` 有 `/:pathMatch(.*)*` catch-all 導向 `NotFoundView`（標記
`meta.public`，未登入使用者打到不存在網址也能直接看到 404，不會先被導去登入頁）。
`main.js` 註冊 `app.config.errorHandler`，把未被個別元件攔截的例外寫進
`shared/errorBoundary.js` 的一個 reactive singleton，`App.vue` 偵測到就整頁換成
`ServerErrorView`——尖峰負載下若後端真的出現未預期例外，使用者看到的是能重新載入
的錯誤頁，不是空白畫面。

## 部署注意事項

- `backend` 是無狀態的請求驅動服務（純 JWT，無 session store），適合 Cloud Run
  這類平台直接水平擴展——這是這次重寫順便解決的既有部署痛點：舊版 worker/beat
  兩個長駐 Celery 程序不適合 Cloud Run，現在排程內建在 app 裡（ShedLock 保正確性），
  不再需要另外設計常駐服務的部署路徑。
- `redis` 建議用 Memorystore for Redis 之類的受管服務，而非在 Cloud Run/GKE 內自架；
  身兼三種用途：Caffeine 快取跨副本的失效訊號來源、登入鎖定計數器
  （`LoginAttemptService`）、ShedLock 排程鎖。
- 環境變數 `JWT_SIGNING_KEY`/`JAVA_FIELD_ENCRYPTION_KEY`/`JAVA_BLIND_INDEX_KEY`
  需要納入 Secret Manager 管理，三者輪替時機不同，不要共用同一把金鑰
  （`JAVA_` 前綴刻意與舊 Django 版的 `FIELD_ENCRYPTION_KEY`/`BLIND_INDEX_KEY`
  分開——就算兩套後端還並存於同一個 repo 期間，也不共用金鑰；Fernet 與 AES-GCM
  是不同演算法，舊密文換演算法後本來就無法用任一把金鑰讀出，這代表 cutover 後
  加密欄位需要重新輸入，對這個 repo 目前的 dev/demo 資料庫規模是可接受的）。
- `CORS_ALLOWED_ORIGINS` 環境變數需要在任何非本機開發環境明確設定成實際的前端
  網域（預設值只涵蓋 `http://localhost:5173`）——`SecurityConfig` 的
  `CorsConfigurationSource` bean 是本輪重寫在真瀏覽器 E2E 測試階段才發現完全沒
  配置過的既有缺口，見上方「open-in-view 與交易邊界」旁的教訓：MockMvc
  同源測試永遠不會踩到 CORS，只有真正跨網域的瀏覽器請求才會。
- `docker compose up` 用的 Postgres volume（`postgres_data_java`）是全新的，
  Flyway baseline 對每個資料表下 `CREATE TABLE`，不是為既有資料庫做增量遷移；
  正式環境的資料庫初始化需要另外規劃（例如先手動跑過 Flyway migration 建立
  空白 schema，再視情況決定是否需要資料匯入）。
- 免費方案的拆分部署（前端 Cloudflare Pages / 後端 Render Web Service / 資料庫
  Neon / Redis Upstash）不需要改 code，三個環境變數涵蓋這些受管服務跟本機
  docker-compose 的差異：`POSTGRES_SSL_MODE=require`（Neon 強制 TLS，本機/
  docker-compose 預設 `disable`）、`REDIS_PASSWORD` + `REDIS_SSL_ENABLED=true`
  （Upstash 需要密碼與 TLS，本機 Redis 兩者都不需要）。`server.port` 另外會優先
  讀取 Render 注入的 `PORT`，沒有才退回 `SERVER_PORT`/`8080`。

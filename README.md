# Manpower — 台灣勞基法出勤/人力管理系統

## 技術棧

- 後端：Java 25 + Spring Boot 4（Spring MVC + Spring Data JPA + Spring Security）+ Hibernate Spatial (PostGIS)
- 前端：Vue 3 + JavaScript + Vite，法式精緻視覺（自架 Playfair Display 字體、香檳/象牙/酒紅/鼠尾草色票）
- 資料庫：PostgreSQL + PostGIS，Flyway 管理 schema migration
- 快取/排程/鎖：Redis（Caffeine 本地快取的跨副本失效訊號、登入鎖定計數器、ShedLock 分散式排程鎖）
- 認證：純 JWT bearer token（無 session fallback，支援水平擴展）
- 本地開發：Docker Compose
- 舊版 Python/Django 後端已封存於 [`backend-python-legacy/`](backend-python-legacy/)，不再維護，僅供對照/備份。

## 快速開始

```bash
cp .env.example .env   # 已內建開發用預設值，可直接使用

docker compose up -d --build
```

`backend` 服務啟動時會自動透過 Flyway 套用 `backend/src/main/resources/db/migration/`
下的 schema migration（`ddl-auto: validate`，不會自動改 schema）。

- 後端：http://localhost:8000（`GET /actuator/health` 健康檢查）
- 前端：http://localhost:5173

首次啟動資料庫是空的，沒有任何帳號。用 `docker compose exec db psql -U manpower -d manpower`
連進資料庫手動建立第一個管理者帳號（`accounts_user` + `accounts_roleassignment`，角色
`SYSTEM_ADMIN`、範圍 `COMPANY_WIDE`），或參考
[`docs/architecture.md`](docs/architecture.md) 的種子資料章節。

## 測試

```bash
cd backend && ./mvnw test    # 需要本機 Docker（Testcontainers 起 Postgres+Redis）
cd frontend && npm test
```

## 架構文件

見 [`docs/architecture.md`](docs/architecture.md)：後端分層慣例、高併發打卡設計、
簽核引擎、法式視覺設計語彙、部署注意事項。

# Manpower — 台灣勞基法出勤/人力管理系統

## 技術棧
- 後端：Python / Django + DRF + GeoDjango (PostGIS)
- 前端：Vue 3 + JavaScript + Vite
- 資料庫：PostgreSQL + PostGIS
- 本地開發：Docker Compose

## 快速開始

```bash
cp .env.example .env   # 已內建開發用預設值，可直接使用

docker compose up -d db
docker compose exec db pg_isready

docker compose build backend
docker compose exec backend python manage.py migrate
docker compose exec backend python manage.py createsuperuser

docker compose up -d backend frontend
```

- 後端：http://localhost:8000/admin
- 前端：http://localhost:5173
- 健康檢查：http://localhost:8000/api/health/

## 測試

```bash
docker compose exec backend pytest
```

## 專案結構

見 `/Users/steven/.claude/plans/floating-yawning-sun.md` 的完整分階段計畫。

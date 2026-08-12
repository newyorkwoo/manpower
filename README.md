# Manpower — 台灣勞基法出勤/人力管理系統

## 技術棧
- 後端：Python / Django + DRF + GeoDjango (PostGIS) + Celery（背景任務/排程）
- 前端：Vue 3 + JavaScript + Vite
- 資料庫：PostgreSQL + PostGIS
- 佇列/排程：Redis + Celery worker + Celery beat
- 本地開發：Docker Compose

## 快速開始

```bash
cp .env.example .env   # 已內建開發用預設值，可直接使用

docker compose up -d db redis
docker compose exec db pg_isready

docker compose build backend frontend
docker compose exec backend python manage.py migrate
docker compose exec backend python manage.py createsuperuser

docker compose up -d backend frontend worker beat
```

- 後端：http://localhost:8000/admin
- 前端：http://localhost:5173
- 健康檢查：http://localhost:8000/api/health/

## 測試

```bash
docker compose exec backend pytest
docker compose exec frontend npm test
```

## 架構文件

見 [`docs/architecture.md`](docs/architecture.md)：後端分層慣例（models/selectors/services）、
前端模組慣例（modules/\*）、簽核引擎設計、Celery 排程、部署注意事項。

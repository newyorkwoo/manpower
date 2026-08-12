"""Celery app 骨架（Phase 0）。

現有系統完全沒有背景工作/排程基礎設施——特休餘額同步（apps.compliance.leave_accrual.
sync_annual_leave_balances）與保存期限清除（apps.common.management.commands.
purge_expired_records）都只能手動或另行外部 cron 執行。這裡先把 worker/beat/broker
三者串起來並用一個 no-op ping 任務驗證，Phase 8 才會加入真正的排程任務。
"""

import os

from celery import Celery

os.environ.setdefault("DJANGO_SETTINGS_MODULE", "config.settings.local")

app = Celery("manpower")
app.config_from_object("django.conf:settings", namespace="CELERY")
app.autodiscover_tasks()


@app.task(bind=True, name="common.ping")
def ping(self):
    return "pong"

"""Celery app 設定。任務本身放在各 app 的 tasks.py（apps.common.tasks、
apps.leave.tasks），這裡只負責建立 app 並透過 autodiscover_tasks() 找到它們。
排程本身（CELERY_BEAT_SCHEDULE）定義在 config/settings/base.py。"""

import os

from celery import Celery

os.environ.setdefault("DJANGO_SETTINGS_MODULE", "config.settings.local")

app = Celery("manpower")
app.config_from_object("django.conf:settings", namespace="CELERY")
app.autodiscover_tasks()

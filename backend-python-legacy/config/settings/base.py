import datetime
from pathlib import Path

import environ
from celery.schedules import crontab

BASE_DIR = Path(__file__).resolve().parent.parent.parent

env = environ.Env()
environ.Env.read_env(BASE_DIR.parent / ".env")

SECRET_KEY = env("DJANGO_SECRET_KEY")
DEBUG = env.bool("DJANGO_DEBUG", default=False)
ALLOWED_HOSTS = env.list("DJANGO_ALLOWED_HOSTS", default=[])

INSTALLED_APPS = [
    "django.contrib.admin",
    "django.contrib.auth",
    "django.contrib.contenttypes",
    "django.contrib.sessions",
    "django.contrib.messages",
    "django.contrib.staticfiles",
    "django.contrib.gis",
    "rest_framework",
    "corsheaders",
    "axes",
    "apps.common",
    "apps.accounts",
    "apps.organizations",
    "apps.employees",
    "apps.locations",
    "apps.audit",
    "apps.attendance",
    "apps.approvals",
    "apps.compliance",
    "apps.leave",
    "apps.reports",
]

MIDDLEWARE = [
    "django.middleware.security.SecurityMiddleware",
    "corsheaders.middleware.CorsMiddleware",
    "django.contrib.sessions.middleware.SessionMiddleware",
    "django.middleware.common.CommonMiddleware",
    "django.middleware.csrf.CsrfViewMiddleware",
    "django.contrib.auth.middleware.AuthenticationMiddleware",
    "django.contrib.messages.middleware.MessageMiddleware",
    "django.middleware.clickjacking.XFrameOptionsMiddleware",
    "axes.middleware.AxesMiddleware",
]

AUTHENTICATION_BACKENDS = [
    "axes.backends.AxesStandaloneBackend",
    "django.contrib.auth.backends.ModelBackend",
]

# 登入端點鎖定機制（見落差分析 D-3）：同一帳號+來源 IP 組合連續失敗達門檻即鎖定，
# 涵蓋 Django Admin 與 /api/auth/token/（simplejwt 內部一樣透過 authenticate() 走
# AUTHENTICATION_BACKENDS，因此兩個入口共用同一套鎖定狀態）。
AXES_FAILURE_LIMIT = 5
AXES_COOLOFF_TIME = datetime.timedelta(minutes=30)
AXES_LOCKOUT_PARAMETERS = ["username", "ip_address"]
AXES_RESET_COOL_OFF_ON_FAILURE_DURING_LOCKOUT = False

ROOT_URLCONF = "config.urls"

TEMPLATES = [
    {
        "BACKEND": "django.template.backends.django.DjangoTemplates",
        "DIRS": [BASE_DIR / "templates"],
        "APP_DIRS": True,
        "OPTIONS": {
            "context_processors": [
                "django.template.context_processors.request",
                "django.contrib.auth.context_processors.auth",
                "django.contrib.messages.context_processors.messages",
            ],
        },
    },
]

WSGI_APPLICATION = "config.wsgi.application"
ASGI_APPLICATION = "config.asgi.application"

DATABASES = {
    "default": {
        "ENGINE": "django.contrib.gis.db.backends.postgis",
        "NAME": env("POSTGRES_DB"),
        "USER": env("POSTGRES_USER"),
        "PASSWORD": env("POSTGRES_PASSWORD"),
        "HOST": env("POSTGRES_HOST", default="db"),
        "PORT": env("POSTGRES_PORT", default="5432"),
    }
}

AUTH_USER_MODEL = "accounts.User"

AUTH_PASSWORD_VALIDATORS = [
    {"NAME": "django.contrib.auth.password_validation.UserAttributeSimilarityValidator"},
    {"NAME": "django.contrib.auth.password_validation.MinimumLengthValidator"},
    {"NAME": "django.contrib.auth.password_validation.CommonPasswordValidator"},
    {"NAME": "django.contrib.auth.password_validation.NumericPasswordValidator"},
]

LANGUAGE_CODE = "zh-hant"
TIME_ZONE = "Asia/Taipei"
USE_I18N = True
USE_TZ = True

STATIC_URL = "static/"
STATIC_ROOT = BASE_DIR / "staticfiles"
STATICFILES_DIRS = [BASE_DIR / "static"]

DEFAULT_AUTO_FIELD = "django.db.models.BigAutoField"

REST_FRAMEWORK = {
    "DEFAULT_AUTHENTICATION_CLASSES": [
        "rest_framework_simplejwt.authentication.JWTAuthentication",
        "rest_framework.authentication.SessionAuthentication",
    ],
    "DEFAULT_PERMISSION_CLASSES": [
        "rest_framework.permissions.IsAuthenticated",
    ],
    "DEFAULT_PAGINATION_CLASS": "apps.common.pagination.StandardPageNumberPagination",
    "PAGE_SIZE": 25,
    # 刻意不設 DEFAULT_THROTTLE_CLASSES（見 apps.common.throttling 的說明）。
    # 這裡只集中定義窄範圍套用端點會用到的速率門檻。
    "DEFAULT_THROTTLE_RATES": {
        "auth-token": "10/min",
        "data-export": "20/hour",
    },
}

SIMPLE_JWT = {
    "ACCESS_TOKEN_LIFETIME": datetime.timedelta(minutes=30),
    "REFRESH_TOKEN_LIFETIME": datetime.timedelta(days=7),
}

# Field-level encryption for PII (e.g. Employee.national_id) — see apps.common.fields.EncryptedCharField
FIELD_ENCRYPTION_KEY = env("FIELD_ENCRYPTION_KEY")

# 加密欄位的盲索引金鑰（見 apps.common.blind_index）。刻意與 FIELD_ENCRYPTION_KEY
# 分開管理：兩者的輪替時機與流程不同，混用同一把金鑰會讓輪替其中一個用途時
# 被迫連動影響另一個。
BLIND_INDEX_KEY = env("BLIND_INDEX_KEY")

# 資料保存期限政策（見落差分析 E-2），供 purge_expired_records 管理指令使用。
# 打卡紀錄依勞基法第 30 條至少保存 5 年，預設值不可低於此門檻。
RETENTION_PUNCH_RECORD_YEARS = env.int("RETENTION_PUNCH_RECORD_YEARS", default=5)
RETENTION_AUDIT_LOG_YEARS = env.int("RETENTION_AUDIT_LOG_YEARS", default=5)

# Celery（見 rewrite 計畫 Phase 0/8）：worker/beat 用同一個 Redis 當 broker 與
# result backend，本地開發足夠。兩個排程任務都排在離峰時段（凌晨），彼此錯開
# 避免同時對資料庫造成負載；rotate_encryption_key 刻意不排程，維持手動觸發
# （見 rewrite 計畫「明確不做的事」：金鑰輪替需要人工協調，不適合無人值守自動執行）。
CELERY_BROKER_URL = env("CELERY_BROKER_URL", default="redis://redis:6379/0")
CELERY_RESULT_BACKEND = env("CELERY_RESULT_BACKEND", default="redis://redis:6379/0")
CELERY_TIMEZONE = TIME_ZONE
CELERY_TASK_TRACK_STARTED = True
CELERY_BEAT_SCHEDULE = {
    "purge-expired-records-nightly": {
        "task": "common.purge_expired_records",
        "schedule": crontab(hour=3, minute=0),
    },
    "sync-annual-leave-balances-nightly": {
        "task": "leave.sync_annual_leave_balances",
        "schedule": crontab(hour=2, minute=0),
    },
}

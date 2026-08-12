from functools import lru_cache

from cryptography.fernet import Fernet
from django.conf import settings
from django.db import models


@lru_cache(maxsize=1)
def _fernet():
    return Fernet(settings.FIELD_ENCRYPTION_KEY.encode())


class _EncryptedFieldMixin:
    """Fernet (AES-128-CBC + HMAC) 加密於資料庫層存取欄位共用邏輯。
    Ciphertext 存為 TEXT，因為長度遠超過明文。"""

    def get_internal_type(self):
        return "TextField"

    def db_type(self, connection):
        return "text"

    def from_db_value(self, value, expression, connection):
        if value is None:
            return value
        return _fernet().decrypt(value.encode()).decode()

    def get_prep_value(self, value):
        value = super().get_prep_value(value)
        if value is None:
            return value
        return _fernet().encrypt(value.encode()).decode()


class EncryptedCharField(_EncryptedFieldMixin, models.CharField):
    """CharField encrypted at rest；max_length 僅用於表單/序列化層驗證明文長度。"""


class EncryptedTextField(_EncryptedFieldMixin, models.TextField):
    """TextField encrypted at rest，供不需要長度上限的自由輸入欄位使用
    （例如可能含健康資訊等特種個資的請假事由，見個資法 §6）。"""

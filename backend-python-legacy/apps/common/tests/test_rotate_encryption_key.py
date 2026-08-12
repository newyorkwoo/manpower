from io import StringIO

import pytest
from cryptography.fernet import Fernet, InvalidToken
from django.conf import settings
from django.core.management import call_command
from django.db import connection

from apps.employees.tests.factories import EmployeeFactory


def _raw_national_id(pk):
    with connection.cursor() as cursor:
        cursor.execute("SELECT national_id FROM employees_employee WHERE id = %s", [str(pk)])
        return cursor.fetchone()[0]


@pytest.mark.django_db
def test_rotate_encryption_key_re_encrypts_existing_rows_under_new_key():
    employee = EmployeeFactory(national_id="A123456789")
    old_key = settings.FIELD_ENCRYPTION_KEY
    new_key = Fernet.generate_key().decode()

    # 用 keyword 參數而非 CLI 風格的字串傳給 call_command，繞過 argparse 的 tokenize——
    # Fernet.generate_key() 產出的 urlsafe-base64 金鑰偶爾會以 "-" 開頭（約 1/64 機率），
    # 若照 CLI 字串傳遞會被 argparse 誤判成另一個旗標，造成間歇性失敗。
    call_command("rotate_encryption_key", old_key=old_key, new_key=new_key, stdout=StringIO())

    raw_value = _raw_national_id(employee.pk)
    assert Fernet(new_key.encode()).decrypt(raw_value.encode()).decode() == "A123456789"
    with pytest.raises(InvalidToken):
        Fernet(old_key.encode()).decrypt(raw_value.encode())


@pytest.mark.django_db
def test_rotate_encryption_key_dry_run_does_not_modify_data():
    employee = EmployeeFactory(national_id="A123456789")
    old_key = settings.FIELD_ENCRYPTION_KEY
    new_key = Fernet.generate_key().decode()
    raw_before = _raw_national_id(employee.pk)

    call_command("rotate_encryption_key", old_key=old_key, new_key=new_key, dry_run=True, stdout=StringIO())

    assert _raw_national_id(employee.pk) == raw_before
    assert Fernet(old_key.encode()).decrypt(raw_before.encode()).decode() == "A123456789"

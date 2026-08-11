from django.db import migrations

from apps.common.fields import _fernet


def _rows(cursor):
    cursor.execute("SELECT id, reason FROM leave_leaverequest WHERE reason IS NOT NULL AND reason <> ''")
    return cursor.fetchall()


def encrypt_existing_reasons(apps, schema_editor):
    """reason 欄位改為 EncryptedTextField 前既有的明文事由，就地改寫為加密值。
    直接用原生 SQL 讀寫，不透過 ORM field descriptor，避免歷史 model 狀態與
    「這批資料到底是不是已加密」互相干擾。"""
    fernet = _fernet()
    with schema_editor.connection.cursor() as cursor:
        for pk, reason in _rows(cursor):
            try:
                fernet.decrypt(reason.encode())
                continue  # 已是加密值（例如 migration 重跑），略過避免二次加密
            except Exception:
                pass
            encrypted = fernet.encrypt(reason.encode()).decode()
            cursor.execute("UPDATE leave_leaverequest SET reason = %s WHERE id = %s", [encrypted, pk])


def decrypt_existing_reasons(apps, schema_editor):
    fernet = _fernet()
    with schema_editor.connection.cursor() as cursor:
        for pk, reason in _rows(cursor):
            try:
                decrypted = fernet.decrypt(reason.encode()).decode()
            except Exception:
                continue
            cursor.execute("UPDATE leave_leaverequest SET reason = %s WHERE id = %s", [decrypted, pk])


class Migration(migrations.Migration):
    dependencies = [
        ("leave", "0006_alter_leaverequest_days_alter_leaverequest_reason"),
    ]

    operations = [
        migrations.RunPython(encrypt_existing_reasons, decrypt_existing_reasons),
    ]

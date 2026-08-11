from cryptography.fernet import Fernet, InvalidToken
from django.apps import apps
from django.core.management.base import BaseCommand
from django.db import connection

from apps.common.fields import _EncryptedFieldMixin


def _encrypted_fields():
    """掃描所有已安裝 app 的 model，找出使用 EncryptedCharField/EncryptedTextField
    的欄位——不硬編欄位清單，避免日後新增加密欄位卻忘記納入輪替範圍。"""
    for model in apps.get_models():
        for field in model._meta.get_fields():
            if isinstance(field, _EncryptedFieldMixin):
                yield model, field


class Command(BaseCommand):
    help = (
        "將所有加密欄位（EncryptedCharField/EncryptedTextField）現有資料，"
        "從舊的 FIELD_ENCRYPTION_KEY 重新加密為新金鑰（見落差分析 E-1 金鑰輪替）。"
        "執行前請先備份資料庫；完成後才將環境變數 FIELD_ENCRYPTION_KEY 換成新金鑰並重啟服務——"
        "順序顛倒會讓應用程式讀到用新金鑰產生、但設定仍是舊金鑰的資料而解密失敗。"
    )

    def add_arguments(self, parser):
        parser.add_argument("--old-key", required=True, help="現行 FIELD_ENCRYPTION_KEY")
        parser.add_argument("--new-key", required=True, help="欲切換的新金鑰")
        parser.add_argument("--dry-run", action="store_true", help="僅回報將異動的筆數，不寫入資料庫")

    def handle(self, *args, **options):
        old_fernet = Fernet(options["old_key"].encode())
        new_fernet = Fernet(options["new_key"].encode())
        dry_run = options["dry_run"]

        total_changed = 0
        for model, field in _encrypted_fields():
            # table/column 名稱來自 Django model metadata（非外部輸入），非使用者可控字串，
            # 這裡用原生 SQL 直接讀寫是為了繞過 field 的 from_db_value/get_prep_value，
            # 避免「這批資料現在是舊金鑰還新金鑰」跟 ORM 的加密狀態互相打架。
            table = model._meta.db_table
            column = field.column
            pk_column = model._meta.pk.column

            with connection.cursor() as cursor:
                cursor.execute(
                    f"SELECT {pk_column}, {column} FROM {table} WHERE {column} IS NOT NULL AND {column} <> ''"
                )
                rows = cursor.fetchall()
                changed = 0
                for pk, value in rows:
                    try:
                        plaintext = old_fernet.decrypt(value.encode())
                    except InvalidToken:
                        self.stderr.write(
                            self.style.WARNING(f"{table}.{column} pk={pk} 無法用舊金鑰解密，略過")
                        )
                        continue
                    new_value = new_fernet.encrypt(plaintext).decode()
                    changed += 1
                    if not dry_run:
                        cursor.execute(
                            f"UPDATE {table} SET {column} = %s WHERE {pk_column} = %s", [new_value, pk]
                        )
                total_changed += changed
                self.stdout.write(f"{table}.{column}：{changed} 筆{'（模擬，未寫入）' if dry_run else '已更新'}")

        if dry_run:
            self.stdout.write(self.style.WARNING(f"dry-run 模式，共 {total_changed} 筆待更新，未寫入任何變更"))
        else:
            self.stdout.write(
                self.style.SUCCESS(
                    f"金鑰輪替完成，共更新 {total_changed} 筆。"
                    "請確認所有應用程式實例的 FIELD_ENCRYPTION_KEY 環境變數已換成新金鑰並重啟後，"
                    "再將舊金鑰從金鑰管理系統中移除。"
                )
            )

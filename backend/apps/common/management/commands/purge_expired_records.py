from django.conf import settings
from django.core.management.base import BaseCommand

from apps.common.services import purge_expired_records


class Command(BaseCommand):
    help = (
        "刪除超過保存期限政策的打卡紀錄與稽核紀錄（見落差分析 E-2）。"
        "個資法要求蒐集目的完成後應刪除，但打卡紀錄依勞基法第 30 條有至少 5 年的法定保存義務，"
        "刪除前務必與法務／HR 確認實際保存年限。預設僅模擬，需加 --confirm 才會真的刪除。"
        "Phase 8 起也可透過 Celery beat 排程執行（見 apps.common.tasks），這個指令保留作為手動操作的薄包裝。"
    )

    def add_arguments(self, parser):
        parser.add_argument("--confirm", action="store_true", help="實際刪除（預設僅顯示將刪除的筆數，不寫入）")

    def handle(self, *args, **options):
        confirm = options["confirm"]
        result = purge_expired_records(confirm=confirm)

        self.stdout.write(
            f"打卡紀錄保存 {settings.RETENTION_PUNCH_RECORD_YEARS} 年（勞基法 §30 最低 5 年）："
            f"{result.punch_cutoff} 以前共 {result.eligible_punch_count} 筆"
        )
        self.stdout.write(
            f"稽核紀錄保存 {settings.RETENTION_AUDIT_LOG_YEARS} 年："
            f"{result.audit_cutoff} 以前共 {result.eligible_audit_count} 筆"
        )

        if not confirm:
            self.stdout.write(self.style.WARNING("dry-run 模式，未刪除任何資料。加上 --confirm 才會實際執行。"))
            return

        if result.protected_punch_count:
            self.stderr.write(
                self.style.ERROR(
                    f"有 {result.protected_punch_count} 筆打卡紀錄仍被補打卡申請參照，無法刪除，請先個別確認後處理。"
                )
            )

        self.stdout.write(
            self.style.SUCCESS(f"已刪除打卡紀錄 {result.deleted_punch_count} 筆、稽核紀錄 {result.deleted_audit_count} 筆")
        )

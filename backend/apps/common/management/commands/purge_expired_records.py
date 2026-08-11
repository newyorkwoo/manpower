from datetime import timedelta

from django.conf import settings
from django.core.management.base import BaseCommand
from django.db.models.deletion import ProtectedError
from django.utils import timezone

from apps.attendance.models import PunchRecord
from apps.audit.models import AuditLog


class Command(BaseCommand):
    help = (
        "刪除超過保存期限政策的打卡紀錄與稽核紀錄（見落差分析 E-2）。"
        "個資法要求蒐集目的完成後應刪除，但打卡紀錄依勞基法第 30 條有至少 5 年的法定保存義務，"
        "刪除前務必與法務／HR 確認實際保存年限。預設僅模擬，需加 --confirm 才會真的刪除。"
    )

    def add_arguments(self, parser):
        parser.add_argument("--confirm", action="store_true", help="實際刪除（預設僅顯示將刪除的筆數，不寫入）")

    def handle(self, *args, **options):
        confirm = options["confirm"]
        now = timezone.now()

        punch_cutoff = now - timedelta(days=365 * settings.RETENTION_PUNCH_RECORD_YEARS)
        audit_cutoff = now - timedelta(days=365 * settings.RETENTION_AUDIT_LOG_YEARS)

        punch_qs = PunchRecord.objects.filter(timestamp__lt=punch_cutoff)
        audit_qs = AuditLog.objects.filter(timestamp__lt=audit_cutoff)

        self.stdout.write(
            f"打卡紀錄保存 {settings.RETENTION_PUNCH_RECORD_YEARS} 年（勞基法 §30 最低 5 年）："
            f"{punch_cutoff.date()} 以前共 {punch_qs.count()} 筆"
        )
        self.stdout.write(
            f"稽核紀錄保存 {settings.RETENTION_AUDIT_LOG_YEARS} 年："
            f"{audit_cutoff.date()} 以前共 {audit_qs.count()} 筆"
        )

        if not confirm:
            self.stdout.write(self.style.WARNING("dry-run 模式，未刪除任何資料。加上 --confirm 才會實際執行。"))
            return

        try:
            deleted_punch, _ = punch_qs.delete()
        except ProtectedError as exc:
            deleted_punch = 0
            self.stderr.write(
                self.style.ERROR(
                    f"有 {len(exc.protected_objects)} 筆打卡紀錄仍被補打卡申請參照，無法刪除，請先個別確認後處理。"
                )
            )

        deleted_audit, _ = audit_qs.delete()

        self.stdout.write(self.style.SUCCESS(f"已刪除打卡紀錄 {deleted_punch} 筆、稽核紀錄 {deleted_audit} 筆"))

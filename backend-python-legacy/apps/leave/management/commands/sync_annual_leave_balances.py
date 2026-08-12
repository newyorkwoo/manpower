from django.core.management.base import BaseCommand

from apps.leave.services import AnnualLeaveTypeNotConfigured, sync_annual_leave_balances_for_all_active_employees


class Command(BaseCommand):
    help = (
        "依到職週年制計算並補齊所有在職員工的特休餘額（僅新增缺少的區間，不覆蓋既有紀錄）。"
        "Phase 8 起也可透過 Celery beat 排程執行（見 apps.leave.tasks），這個指令保留作為手動操作的薄包裝。"
    )

    def handle(self, *args, **options):
        try:
            total_created = sync_annual_leave_balances_for_all_active_employees()
        except AnnualLeaveTypeNotConfigured as exc:
            self.stderr.write(self.style.ERROR(str(exc)))
            return
        self.stdout.write(self.style.SUCCESS(f"完成，共新增 {total_created} 筆特休餘額區間"))

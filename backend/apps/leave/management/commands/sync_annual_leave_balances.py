from django.core.management.base import BaseCommand

from apps.employees.models import Employee, EmploymentStatus
from apps.leave.services import AnnualLeaveTypeNotConfigured, sync_annual_leave_balances


class Command(BaseCommand):
    help = (
        "依到職週年制計算並補齊所有在職員工的特休餘額（僅新增缺少的區間，不覆蓋既有紀錄）。"
        "Phase 8 起也可透過 Celery beat 排程執行，這個指令保留作為手動操作的薄包裝。"
    )

    def handle(self, *args, **options):
        employees = Employee.objects.filter(employment_status=EmploymentStatus.ACTIVE)
        total_created = 0
        for employee in employees:
            try:
                created = sync_annual_leave_balances(employee)
            except AnnualLeaveTypeNotConfigured as exc:
                self.stderr.write(self.style.ERROR(str(exc)))
                return
            total_created += len(created)
            if created:
                self.stdout.write(f"{employee.employee_no}: 新增 {len(created)} 筆特休餘額區間")
        self.stdout.write(self.style.SUCCESS(f"完成，共新增 {total_created} 筆特休餘額區間"))

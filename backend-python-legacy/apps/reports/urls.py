from django.urls import path

from apps.reports.views import LeaveBalanceReportView, MonthlyAttendanceReportView, OvertimePayrollReportView

urlpatterns = [
    path("reports/monthly-attendance/", MonthlyAttendanceReportView.as_view(), name="report-monthly-attendance"),
    path("reports/overtime-payroll/", OvertimePayrollReportView.as_view(), name="report-overtime-payroll"),
    path("reports/leave-balances/", LeaveBalanceReportView.as_view(), name="report-leave-balances"),
]

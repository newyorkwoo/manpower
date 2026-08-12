from django.contrib import admin

from apps.accounts.admin_mixins import EmployeeScopedAdminMixin
from apps.audit.admin_mixins import AuditedAdminMixin
from apps.audit.models import ActionType
from apps.leave.models import LeaveBalance, LeaveRequest, LeaveType, OvertimeRequest


@admin.register(LeaveType)
class LeaveTypeAdmin(admin.ModelAdmin):
    list_display = ("code", "name", "is_paid", "requires_approval", "is_active")
    search_fields = ("code", "name")


@admin.register(LeaveBalance)
class LeaveBalanceAdmin(AuditedAdminMixin, EmployeeScopedAdminMixin, admin.ModelAdmin):
    audit_action_type = ActionType.LEAVE_BALANCE_ADJUSTMENT

    list_display = ("employee", "leave_type", "period_start", "period_end", "granted_days", "used_days")
    list_filter = ("leave_type",)
    search_fields = ("employee__employee_no",)


class ReadOnlyRequestAdmin(EmployeeScopedAdminMixin, admin.ModelAdmin):
    """異動一律走簽核 API（核准/駁回），admin 僅供檢視。"""

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    def has_delete_permission(self, request, obj=None):
        return False


@admin.register(LeaveRequest)
class LeaveRequestAdmin(ReadOnlyRequestAdmin):
    list_display = ("employee", "leave_type", "start_date", "end_date", "days", "status")
    list_filter = ("status", "leave_type")
    search_fields = ("employee__employee_no",)


@admin.register(OvertimeRequest)
class OvertimeRequestAdmin(ReadOnlyRequestAdmin):
    list_display = ("employee", "date", "start_time", "end_time", "hours", "day_type", "total_pay_multiplier", "status")
    list_filter = ("status", "day_type")
    search_fields = ("employee__employee_no",)

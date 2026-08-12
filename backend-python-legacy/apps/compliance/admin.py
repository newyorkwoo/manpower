from django.contrib import admin
from django.utils import timezone

from apps.accounts.admin_mixins import EmployeeScopedAdminMixin
from apps.audit.admin_mixins import AuditedAdminMixin
from apps.audit.models import ActionType
from apps.compliance.models import DataSubjectRequest, DataSubjectRequestStatus, Holiday


@admin.register(Holiday)
class HolidayAdmin(admin.ModelAdmin):
    list_display = ("date", "name", "legal_entity", "is_active")
    list_filter = ("legal_entity", "is_active")
    search_fields = ("name",)


@admin.register(DataSubjectRequest)
class DataSubjectRequestAdmin(AuditedAdminMixin, EmployeeScopedAdminMixin, admin.ModelAdmin):
    """個資法 §3、§11 當事人權利請求受理佇列。刪除等有法定保存義務對照判斷需求的
    請求，處理結果請寫在 resolution_note 供稽核追溯，而非直接於系統中執行刪除。"""

    audit_action_type = ActionType.DATA_SUBJECT_REQUEST_RESOLVED

    list_display = ("employee", "request_type", "status", "created_at", "resolved_by", "resolved_at")
    list_filter = ("request_type", "status")
    search_fields = ("employee__employee_no", "employee__name")
    readonly_fields = ("employee", "request_type", "detail", "created_at", "resolved_by", "resolved_at")
    fields = (
        "employee",
        "request_type",
        "detail",
        "status",
        "resolution_note",
        "resolved_by",
        "resolved_at",
        "created_at",
    )

    def has_add_permission(self, request):
        return False

    def save_model(self, request, obj, form, change):
        if "status" in form.changed_data and obj.status in (
            DataSubjectRequestStatus.RESOLVED,
            DataSubjectRequestStatus.REJECTED,
        ):
            obj.resolved_by = request.user
            obj.resolved_at = timezone.now()
        super().save_model(request, obj, form, change)

from django.contrib import admin
from django.utils import timezone

from apps.accounts.admin_mixins import EmployeeScopedAdminMixin
from apps.attendance.models import DeviceBinding, PunchCorrectionRequest, PunchRecord


@admin.register(PunchRecord)
class PunchRecordAdmin(EmployeeScopedAdminMixin, admin.ModelAdmin):
    list_display = ("employee", "punch_type", "timestamp", "location", "is_anomaly", "anomaly_reasons")
    list_filter = ("punch_type", "is_anomaly", "location")
    search_fields = ("employee__employee_no", "device_id")
    readonly_fields = [f.name for f in PunchRecord._meta.fields]

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    def has_delete_permission(self, request, obj=None):
        return False


@admin.action(description="解綁選定裝置")
def unbind_devices(modeladmin, request, queryset):
    queryset.filter(is_active=True).update(is_active=False, unbound_at=timezone.now(), unbound_by=request.user)


@admin.register(DeviceBinding)
class DeviceBindingAdmin(EmployeeScopedAdminMixin, admin.ModelAdmin):
    list_display = ("employee", "device_id", "is_active", "bound_at", "unbound_at")
    list_filter = ("is_active",)
    search_fields = ("employee__employee_no", "device_id")
    actions = [unbind_devices]


@admin.register(PunchCorrectionRequest)
class PunchCorrectionRequestAdmin(EmployeeScopedAdminMixin, admin.ModelAdmin):
    """異動一律走簽核 API（核准/駁回），admin 僅供檢視。"""

    list_display = ("employee", "action", "punch_type", "corrected_timestamp", "status")
    list_filter = ("status", "action")
    search_fields = ("employee__employee_no",)

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    def has_delete_permission(self, request, obj=None):
        return False

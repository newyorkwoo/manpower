from django.contrib import admin

from apps.approvals.models import ApprovalFlow, ApprovalStep, ApproverDelegation


class ReadOnlyApprovalAdmin(admin.ModelAdmin):
    """簽核狀態只能透過 approve/reject API（apps.approvals.services.
    advance_approval_flow）異動，Admin 僅供檢視——比照 attendance/leave 的申請類
    Admin（PunchRecordAdmin、LeaveRequestAdmin 等）。過去這裡是唯一沒鎖唯讀的
    簽核相關 Admin，可以繞過 API 直接改 ApprovalStep 狀態，跳過餘額檢查等
    業務規則與稽核路徑。"""

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    def has_delete_permission(self, request, obj=None):
        return False


@admin.register(ApprovalFlow)
class ApprovalFlowAdmin(ReadOnlyApprovalAdmin):
    list_display = ("id", "content_type", "object_id", "status", "submitted_by", "submitted_at")
    list_filter = ("status", "content_type")


@admin.register(ApprovalStep)
class ApprovalStepAdmin(ReadOnlyApprovalAdmin):
    list_display = ("approval_flow", "step_order", "approver", "delegated_from", "status", "acted_at")
    list_filter = ("status",)
    search_fields = ("approver__employee_no",)


@admin.register(ApproverDelegation)
class ApproverDelegationAdmin(admin.ModelAdmin):
    """代理人設定沒有對應的 API（見 approvals/urls.py），只能透過 Admin 管理，
    因此維持一般可編輯，不比照上面兩個狀態機記錄鎖唯讀。"""

    list_display = ("delegator", "delegate", "effective_from", "effective_to")
    search_fields = ("delegator__employee_no", "delegate__employee_no")

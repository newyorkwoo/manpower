from django.contrib import admin

from apps.approvals.models import ApprovalFlow, ApprovalStep, ApproverDelegation


@admin.register(ApprovalFlow)
class ApprovalFlowAdmin(admin.ModelAdmin):
    list_display = ("id", "content_type", "object_id", "status", "submitted_by", "submitted_at")
    list_filter = ("status", "content_type")


@admin.register(ApprovalStep)
class ApprovalStepAdmin(admin.ModelAdmin):
    list_display = ("approval_flow", "step_order", "approver", "delegated_from", "status", "acted_at")
    list_filter = ("status",)
    search_fields = ("approver__employee_no",)


@admin.register(ApproverDelegation)
class ApproverDelegationAdmin(admin.ModelAdmin):
    list_display = ("delegator", "delegate", "effective_from", "effective_to")
    search_fields = ("delegator__employee_no", "delegate__employee_no")

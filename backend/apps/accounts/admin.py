from django.contrib import admin
from django.contrib.auth.admin import UserAdmin as BaseUserAdmin

from apps.accounts.forms import UserChangeForm, UserCreationForm
from apps.accounts.models import Role, RoleAssignment, User
from apps.audit.admin_mixins import AuditedAdminMixin
from apps.audit.models import ActionType


def _holds_active_super_admin_role(user):
    return RoleAssignment.objects.active().filter(user=user, role=Role.SUPER_ADMIN).exists()


@admin.register(User)
class UserAdmin(BaseUserAdmin):
    add_form = UserCreationForm
    form = UserChangeForm
    model = User

    list_display = ("employee_no", "is_staff", "is_active")
    list_filter = ("is_staff", "is_active")
    search_fields = ("employee_no",)
    ordering = ("employee_no",)

    fieldsets = (
        (None, {"fields": ("employee_no", "password")}),
        ("權限", {"fields": ("is_active", "is_staff", "is_superuser", "groups", "user_permissions")}),
    )
    add_fieldsets = (
        (None, {"classes": ("wide",), "fields": ("employee_no", "password1", "password2")}),
    )

    def has_delete_permission(self, request, obj=None):
        # 最高管理者帳號不可刪除，避免系統無人有全公司管理權限
        if obj is not None and _holds_active_super_admin_role(obj):
            return False
        return super().has_delete_permission(request, obj)


@admin.register(RoleAssignment)
class RoleAssignmentAdmin(AuditedAdminMixin, admin.ModelAdmin):
    audit_action_type = ActionType.ROLE_ASSIGNMENT_CHANGE

    list_display = ("user", "role", "scope_type", "legal_entity", "department", "effective_from", "effective_to")
    list_filter = ("role", "scope_type")
    search_fields = ("user__employee_no",)

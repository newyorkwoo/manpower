from rest_framework.permissions import BasePermission

from apps.accounts.models import Role
from apps.accounts.selectors import active_role_assignments


class IsAdminRole(BasePermission):
    """SUPER_ADMIN 或 SYSTEM_ADMIN 角色作用中才可通過。用於系統管理者管轄的資源
    （打卡地點主檔、地點授權），一般員工/部門主管不應直接 CRUD 這些資料。"""

    def has_permission(self, request, view):
        if not request.user or not request.user.is_authenticated:
            return False
        return active_role_assignments(request.user).filter(role__in=(Role.SUPER_ADMIN, Role.SYSTEM_ADMIN)).exists()


class IsManagerRole(BasePermission):
    """SUPER_ADMIN / SYSTEM_ADMIN / DEPT_MANAGER 角色作用中才可通過。用於跨員工彙總的
    報表、異常審核等主管職能，一般員工（僅 SELF 範圍）不應存取。"""

    MANAGER_ROLES = (Role.SUPER_ADMIN, Role.SYSTEM_ADMIN, Role.DEPT_MANAGER)

    def has_permission(self, request, view):
        if not request.user or not request.user.is_authenticated:
            return False
        return active_role_assignments(request.user).filter(role__in=self.MANAGER_ROLES).exists()

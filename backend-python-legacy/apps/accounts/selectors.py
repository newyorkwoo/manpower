"""讀取端：角色/資料範圍過濾查詢集合。命名沿用 rewrite 計畫的分層慣例
（selectors.py = 讀取端，services.py = 寫入端），函式簽章與原本的
apps.accounts.scoping 模組完全相同，只是搬了家——所有呼叫端在 Phase 1
已同步改為從這裡 import。"""

from django.db.models import Q

from apps.accounts.models import Role, RoleAssignment, ScopeType
from apps.organizations.models import Department


def active_role_assignments(user, as_of=None):
    return RoleAssignment.objects.active(as_of=as_of).filter(user=user).select_related("legal_entity", "department")


def visible_employees_queryset(user, as_of=None):
    """依使用者當下作用中的角色/資料範圍，回傳可見的 Employee queryset。
    一個使用者可能同時持有多個作用中角色（例如既是部門主管、對自己也是一般員工），
    可見範圍取所有角色的聯集（最寬鬆者為準）。"""
    from apps.employees.models import Employee

    roles = list(active_role_assignments(user, as_of=as_of))
    if not roles:
        return Employee.objects.none()

    if any(role.scope_type == ScopeType.COMPANY_WIDE for role in roles):
        return Employee.objects.all()

    query = Q()
    matched_any = False

    legal_entity_ids = {
        role.legal_entity_id for role in roles if role.scope_type == ScopeType.LEGAL_ENTITY and role.legal_entity_id
    }
    if legal_entity_ids:
        query |= Q(legal_entity_id__in=legal_entity_ids)
        matched_any = True

    department_ids = set()
    for role in roles:
        if role.scope_type == ScopeType.DEPARTMENT and role.department_id:
            department_ids.update(Department.objects.subtree_ids(role.department_id))
    if department_ids:
        query |= Q(department_id__in=department_ids)
        matched_any = True

    if any(role.scope_type == ScopeType.SELF for role in roles):
        employee = getattr(user, "employee", None)
        if employee is not None:
            query |= Q(pk=employee.pk)
            matched_any = True

    if not matched_any:
        return Employee.objects.none()
    return Employee.objects.filter(query).distinct()


def admin_legal_entity_scope(user, as_of=None):
    """回傳 (unrestricted, legal_entity_ids)，供 Location 等純法人層級資源的範圍過濾/寫入驗證共用。
    只考慮 SUPER_ADMIN/SYSTEM_ADMIN 角色，因為打卡地點主檔屬於系統管理者管轄範疇（見角色權限表）。"""
    roles = [
        role
        for role in active_role_assignments(user, as_of=as_of)
        if role.role in (Role.SUPER_ADMIN, Role.SYSTEM_ADMIN)
    ]
    if any(role.scope_type == ScopeType.COMPANY_WIDE for role in roles):
        return True, set()
    legal_entity_ids = {
        role.legal_entity_id for role in roles if role.scope_type == ScopeType.LEGAL_ENTITY and role.legal_entity_id
    }
    return False, legal_entity_ids


def visible_locations_queryset(user, as_of=None):
    from apps.locations.models import Location

    unrestricted, legal_entity_ids = admin_legal_entity_scope(user, as_of=as_of)
    if unrestricted:
        return Location.objects.all()
    if legal_entity_ids:
        return Location.objects.filter(legal_entity_id__in=legal_entity_ids)
    return Location.objects.none()

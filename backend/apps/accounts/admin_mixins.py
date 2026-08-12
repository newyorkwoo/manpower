from apps.accounts.selectors import visible_employees_queryset


class EmployeeScopedAdminMixin:
    """限制 ModelAdmin 查詢集合於使用者角色資料範圍內，比照 API 層的
    visible_employees_queryset。Django 內建的 is_staff/permission 是獨立於
    RoleAssignment 的另一套機制，若不在 Admin 套用同一套範圍限制，任何取得
    is_staff 權限的帳號就能在後台看到全公司員工個資，形成存取控制缺口。"""

    # 從這個 Admin 對應的 model 到 employees.Employee 的 ORM 查詢路徑；
    # 空字串代表這個 model 本身就是 Employee。
    employee_lookup = "employee"

    def get_queryset(self, request):
        queryset = super().get_queryset(request)
        visible = visible_employees_queryset(request.user)
        if self.employee_lookup:
            return queryset.filter(**{f"{self.employee_lookup}__in": visible})
        return queryset.filter(pk__in=visible)

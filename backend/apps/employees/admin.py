from django.contrib import admin

from apps.accounts.admin_mixins import EmployeeScopedAdminMixin
from apps.employees.models import Employee


@admin.register(Employee)
class EmployeeAdmin(EmployeeScopedAdminMixin, admin.ModelAdmin):
    employee_lookup = ""

    list_display = ("employee_no", "name", "department", "employment_status", "is_active")
    list_filter = ("department", "employment_status", "is_active")
    search_fields = ("employee_no", "name")

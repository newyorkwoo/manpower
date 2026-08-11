from django.contrib import admin

from apps.organizations.models import Department, JobGroup, LegalEntity


@admin.register(LegalEntity)
class LegalEntityAdmin(admin.ModelAdmin):
    list_display = ("code", "name", "tax_id", "is_active", "effective_from", "effective_to")
    search_fields = ("code", "name", "tax_id")


@admin.register(Department)
class DepartmentAdmin(admin.ModelAdmin):
    list_display = ("code", "name", "legal_entity", "parent", "manager", "is_active")
    list_filter = ("legal_entity", "is_active")
    search_fields = ("code", "name")


@admin.register(JobGroup)
class JobGroupAdmin(admin.ModelAdmin):
    list_display = ("code", "name", "is_active")
    search_fields = ("code", "name")

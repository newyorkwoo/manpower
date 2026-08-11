from django.contrib import admin
from django.contrib.gis.admin import GISModelAdmin

from apps.audit.admin_mixins import AuditedAdminMixin
from apps.audit.models import ActionType
from apps.locations.models import EmployeeLocationPermission, Location, LocationGroupPermission


@admin.register(Location)
class LocationAdmin(GISModelAdmin):
    list_display = ("code", "name", "legal_entity", "fence_type", "is_active")
    list_filter = ("legal_entity", "fence_type", "is_active")
    search_fields = ("code", "name")


@admin.register(LocationGroupPermission)
class LocationGroupPermissionAdmin(AuditedAdminMixin, admin.ModelAdmin):
    audit_action_type = ActionType.LOCATION_PERMISSION_CHANGE

    list_display = ("department", "job_group", "location", "effective_from", "effective_to")
    list_filter = ("location",)


@admin.register(EmployeeLocationPermission)
class EmployeeLocationPermissionAdmin(AuditedAdminMixin, admin.ModelAdmin):
    audit_action_type = ActionType.LOCATION_PERMISSION_CHANGE

    list_display = (
        "employee",
        "location",
        "is_primary",
        "permission_source",
        "grant_type",
        "effective_from",
        "effective_to",
    )
    list_filter = ("permission_source", "grant_type", "is_primary")
    search_fields = ("employee__employee_no", "location__code")

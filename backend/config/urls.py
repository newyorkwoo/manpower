from django.contrib import admin
from django.urls import include, path

from apps.accounts.views import my_data_export

admin.site.site_header = "人力資源出勤系統 系統管理"
admin.site.site_title = "人力資源出勤系統"
admin.site.index_title = "管理總覽"

urlpatterns = [
    path("admin/", admin.site.urls),
    path("api/", include("apps.common.urls")),
    path("api/auth/", include("apps.accounts.urls")),
    path("api/my-data/export/", my_data_export, name="my-data-export"),
    path("api/", include("apps.employees.urls")),
    path("api/", include("apps.locations.urls")),
    path("api/", include("apps.attendance.urls")),
    path("api/", include("apps.approvals.urls")),
    path("api/", include("apps.leave.urls")),
    path("api/", include("apps.compliance.urls")),
    path("api/", include("apps.reports.urls")),
]

from django.urls import path
from rest_framework.routers import DefaultRouter

from apps.attendance.views import PunchCorrectionRequestViewSet, PunchRecordViewSet, PunchView

router = DefaultRouter()
router.register("punch-records", PunchRecordViewSet, basename="punchrecord")
router.register("punch-corrections", PunchCorrectionRequestViewSet, basename="punchcorrectionrequest")

urlpatterns = [
    path("punch/", PunchView.as_view(), name="punch"),
] + router.urls

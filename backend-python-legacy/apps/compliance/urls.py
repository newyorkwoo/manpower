from rest_framework.routers import DefaultRouter

from apps.compliance.views import DataSubjectRequestViewSet, HolidayViewSet

router = DefaultRouter()
router.register("holidays", HolidayViewSet, basename="holiday")
router.register("data-subject-requests", DataSubjectRequestViewSet, basename="datasubjectrequest")

urlpatterns = router.urls

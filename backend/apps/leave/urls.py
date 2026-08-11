from rest_framework.routers import DefaultRouter

from apps.leave.views import LeaveRequestViewSet, LeaveTypeViewSet, OvertimeRequestViewSet

router = DefaultRouter()
router.register("leave-types", LeaveTypeViewSet, basename="leavetype")
router.register("leave-requests", LeaveRequestViewSet, basename="leaverequest")
router.register("overtime-requests", OvertimeRequestViewSet, basename="overtimerequest")

urlpatterns = router.urls

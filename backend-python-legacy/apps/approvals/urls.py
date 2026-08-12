from rest_framework.routers import DefaultRouter

from apps.approvals.views import ApprovalStepViewSet

router = DefaultRouter()
router.register("approval-steps", ApprovalStepViewSet, basename="approvalstep")

urlpatterns = router.urls

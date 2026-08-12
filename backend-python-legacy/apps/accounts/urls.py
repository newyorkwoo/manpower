from django.urls import path
from rest_framework_simplejwt.views import TokenRefreshView

from apps.accounts.views import (
    MfaTokenObtainPairView,
    me,
    mfa_confirm,
    mfa_disable,
    mfa_setup,
    my_data_export,
    privacy_notice_ack,
)

urlpatterns = [
    path("token/", MfaTokenObtainPairView.as_view(), name="token_obtain_pair"),
    path("token/refresh/", TokenRefreshView.as_view(), name="token_refresh"),
    path("me/", me, name="me"),
    path("privacy-notice/ack/", privacy_notice_ack, name="privacy-notice-ack"),
    path("mfa/setup/", mfa_setup, name="mfa-setup"),
    path("mfa/confirm/", mfa_confirm, name="mfa-confirm"),
    path("mfa/disable/", mfa_disable, name="mfa-disable"),
]

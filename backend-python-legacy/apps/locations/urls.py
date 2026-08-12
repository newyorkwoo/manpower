from django.urls import path
from rest_framework.routers import DefaultRouter

from apps.locations.views import EmployeeLocationPermissionViewSet, LocationViewSet, MyLocationsView

router = DefaultRouter()
router.register("locations", LocationViewSet, basename="location")
router.register("employee-location-permissions", EmployeeLocationPermissionViewSet, basename="employeelocationpermission")

urlpatterns = [
    path("my-locations/", MyLocationsView.as_view(), name="my-locations"),
] + router.urls

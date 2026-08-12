import datetime

import pytest
from django.contrib.gis.geos import Point, Polygon

from apps.locations.geofencing import (
    authorized_locations_queryset,
    check_punch_eligibility,
    has_active_location_permission,
    is_point_within_fence,
)
from apps.locations.models import FenceType, GrantType, PermissionSource
from apps.locations.tests.factories import (
    TAIPEI_101,
    EmployeeLocationPermissionFactory,
    LocationFactory,
    point_offset_north,
)


@pytest.mark.django_db
def test_is_point_within_fence_circle_inside():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)

    assert is_point_within_fence(location, point_offset_north(TAIPEI_101, 50)) is True


@pytest.mark.django_db
def test_is_point_within_fence_circle_outside():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)

    assert is_point_within_fence(location, point_offset_north(TAIPEI_101, 500)) is False


@pytest.mark.django_db
def test_is_point_within_fence_polygon():
    square = Polygon(
        ((121.5, 25.0), (121.6, 25.0), (121.6, 25.1), (121.5, 25.1), (121.5, 25.0)), srid=4326
    )
    location = LocationFactory(
        fence_type=FenceType.POLYGON, fence_radius_meters=None, fence_polygon=square, point=Point(121.55, 25.05, srid=4326)
    )

    assert is_point_within_fence(location, Point(121.55, 25.05, srid=4326)) is True
    assert is_point_within_fence(location, Point(122.0, 26.0, srid=4326)) is False


@pytest.mark.django_db
def test_no_permission_record_means_not_authorized():
    permission = EmployeeLocationPermissionFactory(permission_source=PermissionSource.DEPARTMENT)
    other_location = LocationFactory()

    assert has_active_location_permission(permission.employee, other_location) is False


@pytest.mark.django_db
def test_group_grant_authorizes_employee():
    permission = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.DEPARTMENT, grant_type=GrantType.GRANT
    )

    assert has_active_location_permission(permission.employee, permission.location) is True


@pytest.mark.django_db
def test_individual_revoke_overrides_group_grant():
    group_grant = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.DEPARTMENT, grant_type=GrantType.GRANT
    )
    EmployeeLocationPermissionFactory(
        employee=group_grant.employee,
        location=group_grant.location,
        permission_source=PermissionSource.INDIVIDUAL,
        grant_type=GrantType.REVOKE,
    )

    assert has_active_location_permission(group_grant.employee, group_grant.location) is False


@pytest.mark.django_db
def test_individual_grant_authorizes_without_group_grant():
    permission = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    assert has_active_location_permission(permission.employee, permission.location) is True


@pytest.mark.django_db
def test_expired_individual_revoke_falls_back_to_group_grant():
    group_grant = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.DEPARTMENT, grant_type=GrantType.GRANT
    )
    EmployeeLocationPermissionFactory(
        employee=group_grant.employee,
        location=group_grant.location,
        permission_source=PermissionSource.INDIVIDUAL,
        grant_type=GrantType.REVOKE,
        effective_from=datetime.date(2020, 1, 1),
        effective_to=datetime.date(2021, 1, 1),
    )

    assert has_active_location_permission(group_grant.employee, group_grant.location, as_of=datetime.date(2024, 1, 1)) is True


@pytest.mark.django_db
def test_check_punch_eligibility_is_valid_only_when_both_conditions_met():
    permission = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.DEPARTMENT,
        grant_type=GrantType.GRANT,
        location=LocationFactory(point=TAIPEI_101, fence_radius_meters=100),
    )

    result = check_punch_eligibility(permission.employee, permission.location, point_offset_north(TAIPEI_101, 50))
    assert result.is_authorized_location is True
    assert result.is_within_fence is True
    assert result.is_valid_punch is True

    far_result = check_punch_eligibility(permission.employee, permission.location, point_offset_north(TAIPEI_101, 500))
    assert far_result.is_authorized_location is True
    assert far_result.is_within_fence is False
    assert far_result.is_valid_punch is False


@pytest.mark.django_db
def test_single_location_check_agrees_with_bulk_queryset():
    """has_active_location_permission 現在委派給 authorized_locations_queryset，
    這裡直接驗證兩者對同一批授權資料的判斷一致（消除過去兩份邏輯各自實作、
    可能互相矛盾的風險）。"""
    group_grant = EmployeeLocationPermissionFactory(
        permission_source=PermissionSource.DEPARTMENT, grant_type=GrantType.GRANT
    )
    other_location = LocationFactory()

    authorized_ids = set(authorized_locations_queryset(group_grant.employee).values_list("id", flat=True))

    assert (group_grant.location_id in authorized_ids) == has_active_location_permission(
        group_grant.employee, group_grant.location
    )
    assert (other_location.id in authorized_ids) == has_active_location_permission(
        group_grant.employee, other_location
    )

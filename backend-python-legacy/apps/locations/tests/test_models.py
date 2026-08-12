import datetime

import pytest
from django.contrib.gis.measure import D
from django.db import IntegrityError, transaction

from apps.locations.models import EmployeeLocationPermission, FenceType, Location, LocationGroupPermission
from apps.locations.tests.factories import TAIPEI_101, LocationFactory, point_offset_north
from apps.organizations.tests.factories import DepartmentFactory, JobGroupFactory


@pytest.mark.django_db
def test_point_inside_fence_radius_is_within_range():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    nearby_point = point_offset_north(TAIPEI_101, 50)

    assert Location.objects.filter(pk=location.pk, point__dwithin=(nearby_point, D(m=100))).exists()


@pytest.mark.django_db
def test_point_outside_fence_radius_is_not_within_range():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    far_point = point_offset_north(TAIPEI_101, 500)

    assert not Location.objects.filter(pk=location.pk, point__dwithin=(far_point, D(m=100))).exists()


@pytest.mark.django_db
def test_circle_fence_requires_radius_and_forbids_polygon():
    with pytest.raises(IntegrityError), transaction.atomic():
        LocationFactory(fence_type=FenceType.CIRCLE, fence_radius_meters=None)


@pytest.mark.django_db
def test_location_group_permission_requires_exactly_one_target():
    with pytest.raises(IntegrityError), transaction.atomic():
        LocationGroupPermission.objects.create(
            department=DepartmentFactory(),
            job_group=JobGroupFactory(),
            location=LocationFactory(),
            effective_from=datetime.date(2024, 1, 1),
        )


@pytest.mark.django_db
def test_location_group_permission_rejects_no_target():
    with pytest.raises(IntegrityError), transaction.atomic():
        LocationGroupPermission.objects.create(
            location=LocationFactory(),
            effective_from=datetime.date(2024, 1, 1),
        )

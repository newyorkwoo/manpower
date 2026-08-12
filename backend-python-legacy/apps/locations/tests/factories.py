import datetime

import factory
from django.contrib.gis.geos import Point

from apps.employees.tests.factories import EmployeeFactory
from apps.locations.models import EmployeeLocationPermission, FenceType, Location, LocationGroupPermission, PermissionSource
from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory

# 台北 101 座標，作為測試用的固定基準點
TAIPEI_101 = Point(121.5645, 25.0339, srid=4326)

METERS_PER_DEGREE_LAT = 111_320


def point_offset_north(base: Point, meters: float) -> Point:
    delta_lat = meters / METERS_PER_DEGREE_LAT
    return Point(base.x, base.y + delta_lat, srid=4326)


class LocationFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Location

    code = factory.Sequence(lambda n: f"LOC{n:03d}")
    name = factory.Faker("company")
    legal_entity = factory.SubFactory(LegalEntityFactory)
    point = TAIPEI_101
    fence_type = FenceType.CIRCLE
    fence_radius_meters = 100
    effective_from = datetime.date(2024, 1, 1)


class LocationGroupPermissionFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = LocationGroupPermission

    department = factory.SubFactory(DepartmentFactory)
    location = factory.SubFactory(LocationFactory)
    effective_from = datetime.date(2024, 1, 1)


class EmployeeLocationPermissionFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = EmployeeLocationPermission

    employee = factory.SubFactory(EmployeeFactory)
    location = factory.SubFactory(LocationFactory)
    permission_source = PermissionSource.INDIVIDUAL
    effective_from = datetime.date(2024, 1, 1)

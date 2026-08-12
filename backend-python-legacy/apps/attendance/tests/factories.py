import datetime

import factory
from django.utils import timezone

from apps.attendance.models import CorrectionAction, DeviceBinding, PunchCorrectionRequest, PunchRecord, PunchType
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.tests.factories import TAIPEI_101, LocationFactory


class PunchRecordFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = PunchRecord

    employee = factory.SubFactory(EmployeeFactory)
    location = factory.SubFactory(LocationFactory)
    punch_type = PunchType.CLOCK_IN
    point = TAIPEI_101
    device_id = factory.Sequence(lambda n: f"device-{n}")
    is_within_fence = True
    is_authorized_location = True


class DeviceBindingFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = DeviceBinding

    employee = factory.SubFactory(EmployeeFactory)
    device_id = factory.Sequence(lambda n: f"device-{n}")


class PunchCorrectionRequestFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = PunchCorrectionRequest

    employee = factory.SubFactory(EmployeeFactory)
    action = CorrectionAction.ADD
    location = factory.SubFactory(LocationFactory)
    punch_type = PunchType.CLOCK_IN
    corrected_timestamp = factory.LazyFunction(lambda: timezone.now() - datetime.timedelta(hours=1))
    reason = "忘記打卡"

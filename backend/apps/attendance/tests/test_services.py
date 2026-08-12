import datetime

import pytest
from django.utils import timezone

from apps.attendance.models import AnomalyReason, PunchRecord, PunchType
from apps.attendance.services import MockLocationDetected, evaluate_punch_anomalies, submit_punch
from apps.attendance.tests.factories import PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.models import GrantType, PermissionSource
from apps.locations.tests.factories import TAIPEI_101, EmployeeLocationPermissionFactory, LocationFactory, point_offset_north


@pytest.mark.django_db
def test_evaluate_punch_anomalies_returns_empty_when_everything_valid():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    permission = EmployeeLocationPermissionFactory(
        location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    reasons, eligibility = evaluate_punch_anomalies(
        employee=permission.employee,
        location=location,
        point=point_offset_north(TAIPEI_101, 10),
        accuracy_meters=5,
        device_id="brand-new-device",
        device_timestamp=timezone.now(),
    )

    assert reasons == []
    assert eligibility.is_valid_punch is True


@pytest.mark.django_db
def test_evaluate_punch_anomalies_flags_unauthorized_and_low_accuracy():
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    employee = EmployeeFactory()

    reasons, eligibility = evaluate_punch_anomalies(
        employee=employee,
        location=location,
        point=point_offset_north(TAIPEI_101, 10),
        accuracy_meters=500,
        device_id="brand-new-device",
        device_timestamp=timezone.now(),
    )

    assert AnomalyReason.UNAUTHORIZED_LOCATION in reasons
    assert AnomalyReason.LOW_GPS_ACCURACY in reasons
    assert eligibility.is_valid_punch is False


@pytest.mark.django_db
def test_submit_punch_with_mock_location_raises_and_logs_without_creating_record():
    location = LocationFactory(point=TAIPEI_101)
    employee = EmployeeFactory()

    with pytest.raises(MockLocationDetected):
        submit_punch(
            employee=employee,
            actor=None,
            data={
                "location": location,
                "point": TAIPEI_101,
                "punch_type": PunchType.CLOCK_IN,
                "device_id": "some-device",
                "is_mock_location": True,
            },
        )

    assert PunchRecord.objects.filter(employee=employee).count() == 0
    assert AuditLog.objects.filter(action_type=ActionType.MOCK_LOCATION_DETECTED, object_id=employee.pk).exists()


@pytest.mark.django_db
def test_effective_at_expression_matches_property_for_realtime_and_corrected_punches():
    realtime = PunchRecordFactory()
    corrected = PunchRecordFactory(effective_timestamp=timezone.now() - datetime.timedelta(hours=2))

    annotated = {
        record.id: record.effective_dt
        for record in PunchRecord.objects.filter(id__in=[realtime.id, corrected.id]).annotate(
            effective_dt=PunchRecord.effective_at_expression()
        )
    }

    assert annotated[realtime.id] == realtime.effective_at
    assert annotated[corrected.id] == corrected.effective_at

import datetime

import pytest
from django.utils import timezone
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.attendance.models import AnomalyReason, PunchRecord, PunchType
from apps.attendance.tests.factories import DeviceBindingFactory, PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.models import GrantType, PermissionSource
from apps.locations.tests.factories import TAIPEI_101, EmployeeLocationPermissionFactory, LocationFactory, point_offset_north
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def punch_payload(location, point=None, **overrides):
    point = point or TAIPEI_101
    payload = {
        "location": str(location.id),
        "punch_type": PunchType.CLOCK_IN,
        "point": {"type": "Point", "coordinates": [point.x, point.y]},
        "accuracy_meters": 15.0,
        "device_id": "device-001",
    }
    payload.update(overrides)
    return payload


@pytest.mark.django_db
def test_punch_requires_linked_employee():
    user = UserFactory()  # 沒有關聯 Employee
    location = LocationFactory()

    response = authenticated_client(user).post("/api/punch/", punch_payload(location), format="json")

    assert response.status_code == 403


@pytest.mark.django_db
def test_normal_punch_is_recorded_without_anomaly():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, point=point_offset_north(TAIPEI_101, 20)), format="json"
    )

    assert response.status_code == 201, response.data
    assert response.data["is_anomaly"] is False
    assert response.data["anomaly_reasons"] == []
    assert PunchRecord.objects.count() == 1


@pytest.mark.django_db
def test_unauthorized_location_is_flagged_but_still_recorded():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    # 沒有任何 EmployeeLocationPermission 授權

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, point=point_offset_north(TAIPEI_101, 20)), format="json"
    )

    assert response.status_code == 201
    assert response.data["is_anomaly"] is True
    assert AnomalyReason.UNAUTHORIZED_LOCATION in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_out_of_fence_is_flagged_but_still_recorded():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, point=point_offset_north(TAIPEI_101, 500)), format="json"
    )

    assert response.status_code == 201
    assert response.data["is_anomaly"] is True
    assert AnomalyReason.OUT_OF_FENCE in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_low_gps_accuracy_is_flagged():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, accuracy_meters=150.0), format="json"
    )

    assert response.status_code == 201
    assert AnomalyReason.LOW_GPS_ACCURACY in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_unrecognized_device_is_flagged_when_at_capacity():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )
    DeviceBindingFactory(employee=employee, device_id="device-a")
    DeviceBindingFactory(employee=employee, device_id="device-b")

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, device_id="device-c"), format="json"
    )

    assert response.status_code == 201
    assert AnomalyReason.UNRECOGNIZED_DEVICE in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_clock_drift_is_flagged():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )
    drifted_time = (timezone.now() - datetime.timedelta(minutes=20)).isoformat()

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, device_timestamp=drifted_time), format="json"
    )

    assert response.status_code == 201
    assert AnomalyReason.CLOCK_DRIFT in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_cross_location_punch_same_day_is_flagged():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location_a = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    location_b = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    for location in (location_a, location_b):
        EmployeeLocationPermissionFactory(
            employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
        )
    client = authenticated_client(user)
    client.post("/api/punch/", punch_payload(location_a), format="json")

    response = client.post(
        "/api/punch/", punch_payload(location_b, punch_type=PunchType.CLOCK_OUT), format="json"
    )

    assert response.status_code == 201
    assert AnomalyReason.CROSS_LOCATION in response.data["anomaly_reasons"]


@pytest.mark.django_db
def test_mock_location_is_rejected_and_not_recorded():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(point=TAIPEI_101, fence_radius_meters=100)
    EmployeeLocationPermissionFactory(
        employee=employee, location=location, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    response = authenticated_client(user).post(
        "/api/punch/", punch_payload(location, is_mock_location=True), format="json"
    )

    assert response.status_code == 400
    assert PunchRecord.objects.count() == 0
    assert AuditLog.objects.filter(action_type=ActionType.MOCK_LOCATION_DETECTED, object_id=employee.pk).exists()


@pytest.mark.django_db
def test_punch_record_list_is_scoped_to_dept_manager_department():
    manager_user = UserFactory()
    own_dept = DepartmentFactory()
    other_dept = DepartmentFactory()
    RoleAssignmentFactory(
        user=manager_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=own_dept,
        effective_from=datetime.date(2024, 1, 1),
    )

    in_scope_employee = EmployeeFactory(department=own_dept)
    out_of_scope_employee = EmployeeFactory(department=other_dept)
    location = LocationFactory()
    PunchRecordFactory(employee=in_scope_employee, location=location)
    PunchRecordFactory(employee=out_of_scope_employee, location=location)

    response = authenticated_client(manager_user).get("/api/punch-records/")

    assert response.status_code == 200
    returned_employee_ids = {row["employee"] for row in response.data["results"]}
    assert returned_employee_ids == {in_scope_employee.id}


def _manager_with_employee():
    manager_user = UserFactory()
    department = DepartmentFactory()
    RoleAssignmentFactory(
        user=manager_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=department,
        effective_from=datetime.date(2024, 1, 1),
    )
    employee = EmployeeFactory(department=department)
    return manager_user, employee


@pytest.mark.django_db
def test_punch_records_filterable_by_anomaly_and_reviewed_status():
    manager_user, employee = _manager_with_employee()
    location = LocationFactory()
    PunchRecordFactory(employee=employee, location=location, is_anomaly=True)
    PunchRecordFactory(employee=employee, location=location, is_anomaly=False)

    response = authenticated_client(manager_user).get("/api/punch-records/?is_anomaly=true")

    assert response.status_code == 200
    assert len(response.data["results"]) == 1
    assert response.data["results"][0]["is_anomaly"] is True


@pytest.mark.django_db
def test_manager_can_review_anomaly_punch_record():
    manager_user, employee = _manager_with_employee()
    location = LocationFactory()
    record = PunchRecordFactory(
        employee=employee, location=location, is_anomaly=True, anomaly_reasons=[AnomalyReason.OUT_OF_FENCE]
    )

    response = authenticated_client(manager_user).post(
        f"/api/punch-records/{record.id}/review/", {"note": "已與員工確認，屬合理誤差"}
    )

    assert response.status_code == 200, response.data
    record.refresh_from_db()
    assert record.is_reviewed is True
    assert record.reviewed_by == manager_user
    assert record.review_note == "已與員工確認，屬合理誤差"
    assert record.reviewed_at is not None

    audit_entry = AuditLog.objects.get(action_type=ActionType.ANOMALY_REVIEWED, object_id=record.id)
    assert audit_entry.actor == manager_user
    assert audit_entry.reason == "已與員工確認，屬合理誤差"


@pytest.mark.django_db
def test_reviewing_non_anomaly_record_is_rejected():
    manager_user, employee = _manager_with_employee()
    location = LocationFactory()
    record = PunchRecordFactory(employee=employee, location=location, is_anomaly=False)

    response = authenticated_client(manager_user).post(f"/api/punch-records/{record.id}/review/")

    assert response.status_code == 400


@pytest.mark.django_db
def test_reviewing_already_reviewed_record_is_rejected():
    manager_user, employee = _manager_with_employee()
    location = LocationFactory()
    record = PunchRecordFactory(employee=employee, location=location, is_anomaly=True)
    client = authenticated_client(manager_user)
    client.post(f"/api/punch-records/{record.id}/review/")

    response = client.post(f"/api/punch-records/{record.id}/review/")

    assert response.status_code == 400


@pytest.mark.django_db
def test_plain_employee_cannot_review_anomaly():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )
    location = LocationFactory()
    record = PunchRecordFactory(employee=employee, location=location, is_anomaly=True)

    response = authenticated_client(user).post(f"/api/punch-records/{record.id}/review/")

    assert response.status_code == 403

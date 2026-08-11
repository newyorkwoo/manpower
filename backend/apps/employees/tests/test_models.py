import pytest
from django.db import connection

from apps.employees.tests.factories import EmployeeFactory


@pytest.mark.django_db
def test_national_id_round_trips_through_orm():
    employee = EmployeeFactory(national_id="A123456789")

    refetched = employee.__class__.objects.get(pk=employee.pk)

    assert refetched.national_id == "A123456789"


@pytest.mark.django_db
def test_national_id_is_encrypted_at_rest():
    employee = EmployeeFactory(national_id="A123456789")

    with connection.cursor() as cursor:
        cursor.execute("SELECT national_id FROM employees_employee WHERE id = %s", [str(employee.pk)])
        raw_value = cursor.fetchone()[0]

    assert raw_value != "A123456789"
    assert "A123456789" not in raw_value

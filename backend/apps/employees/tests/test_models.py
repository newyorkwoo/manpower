import pytest
from django.db import IntegrityError, connection, transaction

from apps.common.blind_index import compute_blind_index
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


@pytest.mark.django_db
def test_national_id_index_is_computed_on_save():
    employee = EmployeeFactory(national_id="A123456789")

    assert employee.national_id_index == compute_blind_index("A123456789")


@pytest.mark.django_db
def test_duplicate_national_id_is_rejected_at_db_level():
    """Fernet 密文非確定性，過去完全無法對 national_id 做唯一性約束——
    national_id_index 是解法，這裡驗證它真的在 DB 層級擋下重複身分證字號。"""
    EmployeeFactory(national_id="A123456789")

    with pytest.raises(IntegrityError), transaction.atomic():
        EmployeeFactory(national_id="A123456789")

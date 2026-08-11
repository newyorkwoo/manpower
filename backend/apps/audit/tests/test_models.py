import pytest
from django.contrib.contenttypes.models import ContentType

from apps.audit.tests.factories import AuditLogFactory
from apps.employees.models import Employee
from apps.employees.tests.factories import EmployeeFactory


@pytest.mark.django_db
def test_audit_log_generic_foreign_key_resolves_target():
    employee = EmployeeFactory()
    log = AuditLogFactory(content_type=ContentType.objects.get_for_model(Employee), object_id=employee.pk)

    assert log.target == employee


@pytest.mark.django_db
def test_audit_log_records_old_and_new_value_snapshot():
    log = AuditLogFactory(old_value={"status": "ACTIVE"}, new_value={"status": "SUSPENDED"})

    refetched = log.__class__.objects.get(pk=log.pk)

    assert refetched.old_value == {"status": "ACTIVE"}
    assert refetched.new_value == {"status": "SUSPENDED"}

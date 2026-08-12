import pytest
from django.db import connection

from apps.leave.tests.factories import LeaveRequestFactory


@pytest.mark.django_db
def test_leave_request_reason_round_trips_through_orm():
    leave_request = LeaveRequestFactory(reason="因病須就醫，需請假休養")

    refetched = leave_request.__class__.objects.get(pk=leave_request.pk)

    assert refetched.reason == "因病須就醫，需請假休養"


@pytest.mark.django_db
def test_leave_request_reason_is_encrypted_at_rest():
    leave_request = LeaveRequestFactory(reason="因病須就醫，需請假休養")

    with connection.cursor() as cursor:
        cursor.execute("SELECT reason FROM leave_leaverequest WHERE id = %s", [str(leave_request.pk)])
        raw_value = cursor.fetchone()[0]

    assert raw_value != "因病須就醫，需請假休養"
    assert "因病" not in raw_value

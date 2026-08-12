import datetime

import pytest
from django.utils import timezone

from apps.attendance.anomalies import has_clock_drift, has_cross_location_punch_today
from apps.attendance.tests.factories import PunchRecordFactory
from apps.locations.tests.factories import LocationFactory


@pytest.mark.django_db
def test_no_cross_location_when_no_prior_punch_today():
    location = LocationFactory()
    assert has_cross_location_punch_today(PunchRecordFactory(location=location).employee, location) is False


@pytest.mark.django_db
def test_cross_location_detected_when_prior_punch_at_different_location_today():
    location_a = LocationFactory()
    location_b = LocationFactory()
    first_punch = PunchRecordFactory(location=location_a)

    assert has_cross_location_punch_today(first_punch.employee, location_b) is True


@pytest.mark.django_db
def test_no_cross_location_when_prior_punch_at_same_location():
    location = LocationFactory()
    first_punch = PunchRecordFactory(location=location)

    assert has_cross_location_punch_today(first_punch.employee, location) is False


def test_no_clock_drift_when_device_timestamp_missing():
    assert has_clock_drift(None) is False


def test_no_clock_drift_within_threshold():
    now = timezone.now()
    assert has_clock_drift(now - datetime.timedelta(seconds=60), as_of=now) is False


def test_clock_drift_detected_beyond_threshold():
    now = timezone.now()
    assert has_clock_drift(now - datetime.timedelta(minutes=10), as_of=now) is True

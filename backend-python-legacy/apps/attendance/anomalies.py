from django.utils import timezone

from apps.attendance.models import PunchRecord

CLOCK_DRIFT_THRESHOLD_SECONDS = 300


def has_cross_location_punch_today(employee, location, as_of=None):
    as_of = as_of or timezone.now()
    return PunchRecord.objects.filter(employee=employee, timestamp__date=as_of.date()).exclude(location=location).exists()


def has_clock_drift(device_timestamp, as_of=None):
    if device_timestamp is None:
        return False
    as_of = as_of or timezone.now()
    return abs((as_of - device_timestamp).total_seconds()) > CLOCK_DRIFT_THRESHOLD_SECONDS

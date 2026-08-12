from datetime import timedelta

from apps.compliance.models import Holiday


def count_working_days(start_date, end_date, legal_entity_id):
    """計算 [start_date, end_date] 區間內的工作日數，
    扣除週六日（例假／休息日）與該法人已設定的國定假日。"""
    holiday_dates = set(
        Holiday.objects.filter(
            legal_entity_id=legal_entity_id,
            is_active=True,
            date__gte=start_date,
            date__lte=end_date,
        ).values_list("date", flat=True)
    )
    count = 0
    current = start_date
    while current <= end_date:
        if current.weekday() < 5 and current not in holiday_dates:
            count += 1
        current += timedelta(days=1)
    return count

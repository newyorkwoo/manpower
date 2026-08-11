from decimal import Decimal

import pytest

from apps.compliance.overtime_pay import DayType, overtime_pay_multiplier_breakdown, total_overtime_pay_multiplier


def test_workday_within_first_two_hours():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("1.5"), DayType.WORKDAY)

    assert breakdown == [{"hours": Decimal("1.5"), "multiplier": Decimal("4") / 3}]


def test_workday_beyond_two_hours_uses_second_tier():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("3"), DayType.WORKDAY)

    assert breakdown == [
        {"hours": Decimal("2"), "multiplier": Decimal("4") / 3},
        {"hours": Decimal("1"), "multiplier": Decimal("5") / 3},
    ]


def test_rest_day_full_tiers():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("10"), DayType.REST_DAY)

    assert breakdown == [
        {"hours": Decimal("2"), "multiplier": Decimal("4") / 3},
        {"hours": Decimal("6"), "multiplier": Decimal("5") / 3},
        {"hours": Decimal("2"), "multiplier": Decimal("8") / 3},
    ]


def test_rest_day_within_first_two_hours_only():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("1"), DayType.REST_DAY)

    assert breakdown == [{"hours": Decimal("1"), "multiplier": Decimal("4") / 3}]


def test_holiday_within_eight_hours_is_doubled():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("8"), DayType.HOLIDAY)

    assert breakdown == [{"hours": Decimal("8"), "multiplier": Decimal("2")}]


def test_holiday_beyond_eight_hours_falls_back_to_workday_tiers():
    breakdown = overtime_pay_multiplier_breakdown(Decimal("9"), DayType.HOLIDAY)

    assert breakdown == [
        {"hours": Decimal("8"), "multiplier": Decimal("2")},
        {"hours": Decimal("1"), "multiplier": Decimal("4") / 3},
    ]


def test_unknown_day_type_raises():
    with pytest.raises(ValueError):
        overtime_pay_multiplier_breakdown(Decimal("1"), "NOT_A_DAY_TYPE")


def test_total_overtime_pay_multiplier_sums_breakdown():
    total = total_overtime_pay_multiplier(Decimal("3"), DayType.WORKDAY)

    assert total == Decimal("2") * (Decimal("4") / 3) + Decimal("1") * (Decimal("5") / 3)

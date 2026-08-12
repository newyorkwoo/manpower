from decimal import Decimal

from django.db import models


class DayType(models.TextChoices):
    WORKDAY = "WORKDAY", "平日"
    REST_DAY = "REST_DAY", "休息日"
    HOLIDAY = "HOLIDAY", "國定假日/例假"


def overtime_pay_multiplier_breakdown(hours, day_type: str) -> list[dict]:
    """依勞基法第 24 條、第 39 條最低標準計算加班費率級距。
    回傳 [{"hours": Decimal, "multiplier": Decimal}, ...]，multiplier 為相對平日正常時薪的倍數。

    - 平日延長工時：前2小時 4/3 倍，再2小時 5/3 倍
    - 休息日出勤：前2小時 4/3 倍，2~8小時 5/3 倍，超過8小時 8/3 倍
    - 國定假日/例假出勤：前8小時工資加倍發給（2倍），超過8小時部分比照平日延長工時計算
    """
    hours = Decimal(hours)
    breakdown = []

    if day_type == DayType.WORKDAY:
        first = min(hours, Decimal("2"))
        breakdown.append({"hours": first, "multiplier": Decimal("4") / 3})
        remaining = hours - first
        if remaining > 0:
            # 勞基法平日延長工時級距僅明訂前4小時（4/3、5/3），超過部分沿用最後一級距倍率，
            # 實務上應避免超時工作或另行議定，此處僅作費率下限計算
            breakdown.append({"hours": remaining, "multiplier": Decimal("5") / 3})

    elif day_type == DayType.REST_DAY:
        first = min(hours, Decimal("2"))
        breakdown.append({"hours": first, "multiplier": Decimal("4") / 3})
        remaining = hours - first
        if remaining > 0:
            second = min(remaining, Decimal("6"))
            breakdown.append({"hours": second, "multiplier": Decimal("5") / 3})
            remaining -= second
        if remaining > 0:
            breakdown.append({"hours": remaining, "multiplier": Decimal("8") / 3})

    elif day_type == DayType.HOLIDAY:
        first = min(hours, Decimal("8"))
        breakdown.append({"hours": first, "multiplier": Decimal("2")})
        remaining = hours - first
        if remaining > 0:
            breakdown.extend(overtime_pay_multiplier_breakdown(remaining, DayType.WORKDAY))

    else:
        raise ValueError(f"未知的日型態: {day_type}")

    return breakdown


def total_overtime_pay_multiplier(hours, day_type: str) -> Decimal:
    breakdown = overtime_pay_multiplier_breakdown(hours, day_type)
    return sum((item["hours"] * item["multiplier"] for item in breakdown), Decimal("0"))

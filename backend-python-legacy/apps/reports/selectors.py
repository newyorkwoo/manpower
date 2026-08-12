"""讀取端：報表用的彙總查詢。過去這些查詢邏輯（annotate/aggregate pipeline）直接寫在
apps.reports.views 的三個 APIView.get() 裡，每個 view 各自重複一份 scoping/彙總樣板；
現在集中在這裡，views.py 只負責處理 HTTP 請求/回應。"""

from __future__ import annotations

from calendar import monthrange
from datetime import date
from decimal import Decimal

from django.db.models import Count, Q, Sum
from django.db.models.functions import TruncDate

from apps.attendance.models import PunchRecord, PunchType
from apps.leave.models import LeaveBalance, LeaveRequest, LeaveRequestStatus, OvertimeRequest, OvertimeRequestStatus
from apps.leave.services import count_leave_days


def monthly_punch_stats(employee_ids, year, month):
    """回傳 {employee_id: {"work_days": int, "anomaly_count": int}}，
    以 effective_at（而非伺服器寫入時間 timestamp）為準，見 PunchRecord.effective_at。"""
    return {
        row["employee_id"]: row
        for row in (
            PunchRecord.objects.filter(employee_id__in=employee_ids)
            .annotate(effective_dt=PunchRecord.effective_at_expression())
            .annotate(effective_day=TruncDate("effective_dt"))
            .filter(effective_dt__year=year, effective_dt__month=month)
            .values("employee_id")
            .annotate(
                work_days=Count("effective_day", filter=Q(punch_type=PunchType.CLOCK_IN), distinct=True),
                anomaly_count=Count("id", filter=Q(is_anomaly=True)),
            )
        )
    }


def monthly_overtime_hours(employee_ids, year, month):
    """回傳 {employee_id: total_hours}，僅計入已核准的加班申請。"""
    return {
        row["employee_id"]: row["total_hours"]
        for row in (
            OvertimeRequest.objects.filter(
                employee_id__in=employee_ids,
                status=OvertimeRequestStatus.APPROVED,
                date__year=year,
                date__month=month,
            )
            .values("employee_id")
            .annotate(total_hours=Sum("hours"))
        )
    }


def monthly_leave_days(employee_ids, year, month):
    """回傳 {employee_id: total_days}。

    修正已知簡化：舊版直接用 `start_date__year=year, start_date__month=month` 篩選，
    把整段請假天數全部歸屬給起始月——跨月請假（例如 5/30～6/2）的後半段完全不會
    出現在結束月份（6月）的報表裡。這裡改成抓取「與該月有重疊」的請假申請
    （start_date <= 月底 AND end_date >= 月初），再用 count_leave_days 依實際交集
    裁切後才計入天數。無法單純用 SQL Sum 聚合（工作日計算依賴國定假日表，
    不是可向量化的純日期運算），改成逐筆在 Python 端計算後加總——報表期間內
    需簽核的請假申請筆數量級不高，這個成本可接受。"""
    month_start = date(year, month, 1)
    month_end = date(year, month, monthrange(year, month)[1])

    overlapping = LeaveRequest.objects.filter(
        employee_id__in=employee_ids,
        status=LeaveRequestStatus.APPROVED,
        start_date__lte=month_end,
        end_date__gte=month_start,
    ).select_related("employee")

    totals: dict = {}
    for leave_request in overlapping:
        overlap_start = max(leave_request.start_date, month_start)
        overlap_end = min(leave_request.end_date, month_end)
        days = count_leave_days(overlap_start, overlap_end, leave_request.employee.legal_entity_id)
        totals[leave_request.employee_id] = totals.get(leave_request.employee_id, Decimal("0")) + Decimal(days)

    # LeaveRequest.days 是 DecimalField(max_digits=5, decimal_places=2)，報表輸出的天數
    # 格式沿用同樣的兩位小數精度（"1.00" 而非 "1"），跟其餘 API 回應的天數格式一致。
    return {employee_id: total.quantize(Decimal("0.01")) for employee_id, total in totals.items()}


def overtime_payroll_queryset(employees, year, month):
    return (
        OvertimeRequest.objects.filter(
            employee__in=employees,
            status=OvertimeRequestStatus.APPROVED,
            date__year=year,
            date__month=month,
        )
        .select_related("employee")
        .order_by("employee__employee_no", "date")
    )


def leave_balance_queryset(employees, as_of):
    return (
        LeaveBalance.objects.filter(employee__in=employees, period_start__lte=as_of, period_end__gte=as_of)
        .select_related("employee", "leave_type")
        .order_by("employee__employee_no", "leave_type__code")
    )

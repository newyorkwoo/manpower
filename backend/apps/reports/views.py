from decimal import Decimal

from django.contrib.contenttypes.models import ContentType
from django.db.models import Count, Q, Sum
from django.db.models.functions import Coalesce, TruncDate
from rest_framework.exceptions import ValidationError
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from apps.accounts.permissions import IsManagerRole
from apps.accounts.selectors import visible_employees_queryset
from apps.attendance.models import PunchRecord, PunchType
from apps.audit.models import ActionType, AuditLog
from apps.leave.models import LeaveBalance, LeaveRequest, LeaveRequestStatus, OvertimeRequest, OvertimeRequestStatus
from apps.reports.csv_export import csv_response


def _log_bulk_export(request, report_name, row_count, **params):
    """跨員工的批量匯出留痕（見落差分析 F-1）：這是比自助匯出風險更高的操作，
    一旦帳號被盜用即可能一次外洩大量員工個資，事後追查需要知道「誰、匯出了什麼範圍」。"""
    AuditLog.objects.create(
        actor=request.user,
        action_type=ActionType.DATA_EXPORT,
        content_type=ContentType.objects.get_for_model(request.user),
        object_id=request.user.pk,
        reason=f"報表匯出：{report_name}",
        new_value={"row_count": row_count, **params},
        ip_address=request.META.get("REMOTE_ADDR"),
        user_agent=request.META.get("HTTP_USER_AGENT", ""),
    )


def _parse_year_month(request):
    try:
        year = int(request.query_params["year"])
        month = int(request.query_params["month"])
    except KeyError:
        raise ValidationError({"detail": "請提供 year 與 month 參數。"})
    except ValueError:
        raise ValidationError({"detail": "year 與 month 必須為整數。"})
    if not 1 <= month <= 12:
        raise ValidationError({"detail": "month 必須介於 1 到 12 之間。"})
    return year, month


class MonthlyAttendanceReportView(APIView):
    """單月出勤全貌：出勤天數、異常次數、加班時數、請假天數，依員工彙總。
    出勤天數/異常次數以 effective_at（補打卡核准後的實際時間，見 PunchRecord.effective_at）為準，
    而非 timestamp（伺服器寫入時間），避免補登的缺勤日被排除在報表外。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        year, month = _parse_year_month(request)
        employees = list(
            visible_employees_queryset(request.user).select_related("department").order_by("employee_no")
        )
        employee_ids = [e.id for e in employees]

        punch_stats = {
            row["employee_id"]: row
            for row in (
                PunchRecord.objects.filter(employee_id__in=employee_ids)
                .annotate(effective_dt=Coalesce("effective_timestamp", "timestamp"))
                .annotate(effective_day=TruncDate("effective_dt"))
                .filter(effective_dt__year=year, effective_dt__month=month)
                .values("employee_id")
                .annotate(
                    work_days=Count("effective_day", filter=Q(punch_type=PunchType.CLOCK_IN), distinct=True),
                    anomaly_count=Count("id", filter=Q(is_anomaly=True)),
                )
            )
        }

        overtime_stats = {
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

        # 簡化計算：以請假起始日所屬月份歸屬天數，跨月請假不會被拆分計入結束月份
        leave_stats = {
            row["employee_id"]: row["total_days"]
            for row in (
                LeaveRequest.objects.filter(
                    employee_id__in=employee_ids,
                    status=LeaveRequestStatus.APPROVED,
                    start_date__year=year,
                    start_date__month=month,
                )
                .values("employee_id")
                .annotate(total_days=Sum("days"))
            )
        }

        rows = []
        for employee in employees:
            stats = punch_stats.get(employee.id, {})
            rows.append(
                {
                    "employee_id": str(employee.id),
                    "employee_no": employee.employee_no,
                    "name": employee.name,
                    "department": employee.department.name,
                    "work_days": stats.get("work_days", 0),
                    "anomaly_count": stats.get("anomaly_count", 0),
                    "overtime_hours": str(overtime_stats.get(employee.id, Decimal("0"))),
                    "leave_days": str(leave_stats.get(employee.id, Decimal("0"))),
                }
            )

        if request.query_params.get("export") == "csv":
            _log_bulk_export(request, "月度出勤報表", len(rows), year=year, month=month)
            return csv_response(
                f"monthly-attendance-{year}-{month:02d}.csv",
                ["員工編號", "姓名", "部門", "出勤天數", "異常次數", "加班時數", "請假天數"],
                [
                    (r["employee_no"], r["name"], r["department"], r["work_days"], r["anomaly_count"],
                     r["overtime_hours"], r["leave_days"])
                    for r in rows
                ],
            )
        return Response({"year": year, "month": month, "results": rows})


class OvertimePayrollReportView(APIView):
    """已核准加班明細，含依勞基法最低標準計算的費率倍數，供交付薪資作業使用。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        year, month = _parse_year_month(request)
        employees = visible_employees_queryset(request.user)

        queryset = (
            OvertimeRequest.objects.filter(
                employee__in=employees,
                status=OvertimeRequestStatus.APPROVED,
                date__year=year,
                date__month=month,
            )
            .select_related("employee")
            .order_by("employee__employee_no", "date")
        )

        rows = [
            {
                "employee_no": r.employee.employee_no,
                "name": r.employee.name,
                "date": r.date.isoformat(),
                "start_time": r.start_time.isoformat(),
                "end_time": r.end_time.isoformat(),
                "hours": str(r.hours),
                "day_type": r.get_day_type_display(),
                "total_pay_multiplier": str(r.total_pay_multiplier) if r.total_pay_multiplier is not None else "",
            }
            for r in queryset
        ]

        if request.query_params.get("export") == "csv":
            _log_bulk_export(request, "加班費報表", len(rows), year=year, month=month)
            return csv_response(
                f"overtime-payroll-{year}-{month:02d}.csv",
                ["員工編號", "姓名", "日期", "開始時間", "結束時間", "時數", "日別", "費率倍數"],
                [
                    (r["employee_no"], r["name"], r["date"], r["start_time"], r["end_time"], r["hours"],
                     r["day_type"], r["total_pay_multiplier"])
                    for r in rows
                ],
            )
        return Response({"year": year, "month": month, "results": rows})


class LeaveBalanceReportView(APIView):
    """特休（及其他假別）餘額現況，依請求時間點篩選涵蓋該日的額度區間。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        as_of = request.query_params.get("as_of")
        if not as_of:
            from django.utils import timezone

            as_of = timezone.localdate().isoformat()

        employees = visible_employees_queryset(request.user)
        queryset = (
            LeaveBalance.objects.filter(
                employee__in=employees, period_start__lte=as_of, period_end__gte=as_of
            )
            .select_related("employee", "leave_type")
            .order_by("employee__employee_no", "leave_type__code")
        )

        rows = [
            {
                "employee_no": b.employee.employee_no,
                "name": b.employee.name,
                "leave_type": b.leave_type.name,
                "period_start": b.period_start.isoformat(),
                "period_end": b.period_end.isoformat(),
                "granted_days": str(b.granted_days),
                "used_days": str(b.used_days),
                "remaining_days": str(b.remaining_days),
            }
            for b in queryset
        ]

        if request.query_params.get("export") == "csv":
            _log_bulk_export(request, "特休餘額報表", len(rows), as_of=as_of)
            return csv_response(
                f"leave-balances-{as_of}.csv",
                ["員工編號", "姓名", "假別", "期間起", "期間迄", "核發天數", "已用天數", "剩餘天數"],
                [
                    (r["employee_no"], r["name"], r["leave_type"], r["period_start"], r["period_end"],
                     r["granted_days"], r["used_days"], r["remaining_days"])
                    for r in rows
                ],
            )
        return Response({"as_of": as_of, "results": rows})

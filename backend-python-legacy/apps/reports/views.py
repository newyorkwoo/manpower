from rest_framework.exceptions import ValidationError
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from apps.accounts.permissions import IsManagerRole
from apps.common.throttling import ScopedRateThrottle
from apps.reports.csv_export import csv_response
from apps.reports.services import build_leave_balance_rows, build_monthly_attendance_rows, build_overtime_payroll_rows, record_report_export


class ThrottledExportMixin:
    """只有 ?export=csv 的批量匯出請求才套用節流（見 apps.common.throttling 的說明：
    一個被盜用的主管帳號一次匯出大量員工資料的風險，高於一般瀏覽報表的情境），
    一般 JSON 瀏覽不受影響。"""

    def get_throttles(self):
        if self.request.query_params.get("export") == "csv":
            self.throttle_scope = "data-export"
            return [ScopedRateThrottle()]
        return []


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


class MonthlyAttendanceReportView(ThrottledExportMixin, APIView):
    """單月出勤全貌：出勤天數、異常次數、加班時數、請假天數，依員工彙總。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        year, month = _parse_year_month(request)
        rows = build_monthly_attendance_rows(request.user, year, month)

        if request.query_params.get("export") == "csv":
            record_report_export(request=request, report_name="月度出勤報表", row_count=len(rows), year=year, month=month)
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


class OvertimePayrollReportView(ThrottledExportMixin, APIView):
    """已核准加班明細，含依勞基法最低標準計算的費率倍數，供交付薪資作業使用。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        year, month = _parse_year_month(request)
        rows = build_overtime_payroll_rows(request.user, year, month)

        if request.query_params.get("export") == "csv":
            record_report_export(request=request, report_name="加班費報表", row_count=len(rows), year=year, month=month)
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


class LeaveBalanceReportView(ThrottledExportMixin, APIView):
    """特休（及其他假別）餘額現況，依請求時間點篩選涵蓋該日的額度區間。"""

    permission_classes = [IsAuthenticated, IsManagerRole]

    def get(self, request):
        as_of = request.query_params.get("as_of")
        if not as_of:
            from django.utils import timezone

            as_of = timezone.localdate().isoformat()

        rows = build_leave_balance_rows(request.user, as_of)

        if request.query_params.get("export") == "csv":
            record_report_export(request=request, report_name="特休餘額報表", row_count=len(rows), as_of=as_of)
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

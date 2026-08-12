"""寫入端（就報表而言，唯一的「寫入」是稽核紀錄）：把彙總查詢結果轉成報表列，
以及批量匯出的稽核紀錄。"""

from __future__ import annotations

from decimal import Decimal

from apps.accounts.selectors import visible_employees_queryset
from apps.audit.models import ActionType
from apps.common.audit import record_audit_event
from apps.reports.selectors import (
    leave_balance_queryset,
    monthly_leave_days,
    monthly_overtime_hours,
    monthly_punch_stats,
    overtime_payroll_queryset,
)


def build_monthly_attendance_rows(user, year, month):
    employees = list(visible_employees_queryset(user).select_related("department").order_by("employee_no"))
    employee_ids = [e.id for e in employees]

    punch_stats = monthly_punch_stats(employee_ids, year, month)
    overtime_stats = monthly_overtime_hours(employee_ids, year, month)
    leave_stats = monthly_leave_days(employee_ids, year, month)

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
    return rows


def build_overtime_payroll_rows(user, year, month):
    employees = visible_employees_queryset(user)
    return [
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
        for r in overtime_payroll_queryset(employees, year, month)
    ]


def build_leave_balance_rows(user, as_of):
    employees = visible_employees_queryset(user)
    return [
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
        for b in leave_balance_queryset(employees, as_of)
    ]


def record_report_export(*, request, report_name, row_count, **params):
    """跨員工的批量匯出留痕：這是比自助匯出風險更高的操作，一旦帳號被盜用即可能
    一次外洩大量員工個資，事後追查需要知道「誰、匯出了什麼範圍」。改走
    apps.common.audit.record_audit_event 共用入口（過去是直接呼叫
    AuditLog.objects.create()）。"""
    return record_audit_event(
        actor=request.user,
        action=ActionType.DATA_EXPORT,
        target=request.user,
        after={"row_count": row_count, **params},
        reason=f"報表匯出：{report_name}",
        request=request,
    )

from celery import shared_task

from apps.leave.services import sync_annual_leave_balances_for_all_active_employees


@shared_task(name="leave.sync_annual_leave_balances")
def sync_annual_leave_balances_task():
    return sync_annual_leave_balances_for_all_active_employees()

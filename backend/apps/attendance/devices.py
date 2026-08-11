from apps.attendance.models import DeviceBinding

MAX_ACTIVE_DEVICES_PER_EMPLOYEE = 2


def resolve_device_binding(employee, device_id):
    """回傳 (is_recognized, binding)。
    已綁定裝置直接放行；未達裝置數上限的新裝置自動綁定（自助換機情境）；
    已達上限的新裝置視為未綁定，仍允許打卡但標記異常，需管理者於 admin 解綁舊裝置。"""
    existing = DeviceBinding.objects.filter(employee=employee, device_id=device_id, is_active=True).first()
    if existing is not None:
        return True, existing

    active_count = DeviceBinding.objects.filter(employee=employee, is_active=True).count()
    if active_count < MAX_ACTIVE_DEVICES_PER_EMPLOYEE:
        binding = DeviceBinding.objects.create(employee=employee, device_id=device_id)
        return True, binding

    return False, None

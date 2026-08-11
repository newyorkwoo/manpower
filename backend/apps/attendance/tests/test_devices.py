import pytest

from apps.attendance.devices import resolve_device_binding
from apps.attendance.models import DeviceBinding
from apps.attendance.tests.factories import DeviceBindingFactory
from apps.employees.tests.factories import EmployeeFactory


@pytest.mark.django_db
def test_known_device_is_recognized_without_creating_new_binding():
    binding = DeviceBindingFactory()

    is_recognized, resolved = resolve_device_binding(binding.employee, binding.device_id)

    assert is_recognized is True
    assert resolved == binding
    assert DeviceBinding.objects.filter(employee=binding.employee).count() == 1


@pytest.mark.django_db
def test_new_device_is_auto_bound_when_under_capacity():
    employee = EmployeeFactory()

    is_recognized, binding = resolve_device_binding(employee, "brand-new-device")

    assert is_recognized is True
    assert binding.device_id == "brand-new-device"
    assert DeviceBinding.objects.filter(employee=employee, is_active=True).count() == 1


@pytest.mark.django_db
def test_third_device_is_not_recognized_when_at_capacity():
    employee = EmployeeFactory()
    DeviceBindingFactory(employee=employee, device_id="device-a")
    DeviceBindingFactory(employee=employee, device_id="device-b")

    is_recognized, binding = resolve_device_binding(employee, "device-c")

    assert is_recognized is False
    assert binding is None
    assert DeviceBinding.objects.filter(employee=employee, is_active=True).count() == 2


@pytest.mark.django_db
def test_unbound_device_slot_is_reclaimed():
    employee = EmployeeFactory()
    DeviceBindingFactory(employee=employee, device_id="device-a")
    old = DeviceBindingFactory(employee=employee, device_id="device-b")
    old.is_active = False
    old.save()

    is_recognized, binding = resolve_device_binding(employee, "device-c")

    assert is_recognized is True
    assert DeviceBinding.objects.filter(employee=employee, is_active=True).count() == 2

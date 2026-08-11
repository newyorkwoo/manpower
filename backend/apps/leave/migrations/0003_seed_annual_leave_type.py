from django.db import migrations

from apps.compliance.leave_accrual import ANNUAL_LEAVE_TYPE_CODE


def seed_annual_leave_type(apps, schema_editor):
    LeaveType = apps.get_model("leave", "LeaveType")
    LeaveType.objects.get_or_create(
        code=ANNUAL_LEAVE_TYPE_CODE,
        defaults={"name": "特休", "is_paid": True, "requires_approval": True},
    )


def remove_annual_leave_type(apps, schema_editor):
    LeaveType = apps.get_model("leave", "LeaveType")
    LeaveType.objects.filter(code=ANNUAL_LEAVE_TYPE_CODE).delete()


class Migration(migrations.Migration):
    dependencies = [
        ("leave", "0002_overtimerequest_day_type_and_more"),
    ]

    operations = [
        migrations.RunPython(seed_annual_leave_type, remove_annual_leave_type),
    ]

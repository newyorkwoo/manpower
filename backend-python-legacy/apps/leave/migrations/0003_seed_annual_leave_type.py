from django.db import migrations

# 直接寫死字面值，不 import 應用程式碼——遷移檔案應該是自我完備的快照，
# 不該依賴會持續演進的應用程式常數（這裡曾經 import
# apps.compliance.leave_accrual.ANNUAL_LEAVE_TYPE_CODE，該常數搬到
# apps.leave.services 後這個 import 就會斷掉，凸顯了原本的耦合問題）。
ANNUAL_LEAVE_TYPE_CODE = "ANNUAL"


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

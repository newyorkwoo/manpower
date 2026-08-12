from django.db import migrations

# 依勞基法及性別工作平等法規定之常見假別（特休已於 0003 建立）。
# is_paid 為現行 schema 僅有的布林欄位，病假／生理假等法定「工資折半」假別
# 以 True 表示「仍有薪資給付」，實際折算比例屬於薪資計算範疇，不在此欄位表達。
STATUTORY_LEAVE_TYPES = [
    {"code": "PERSONAL", "name": "事假", "is_paid": False},
    {"code": "SICK", "name": "病假", "is_paid": True},
    {"code": "MARRIAGE", "name": "婚假", "is_paid": True},
    {"code": "BEREAVEMENT", "name": "喪假", "is_paid": True},
    {"code": "MATERNITY", "name": "產假", "is_paid": True},
    {"code": "PATERNITY", "name": "陪產檢及陪產假", "is_paid": True},
    {"code": "MENSTRUAL", "name": "生理假", "is_paid": True},
    {"code": "FAMILY_CARE", "name": "家庭照顧假", "is_paid": False},
    {"code": "OCCUPATIONAL_INJURY", "name": "公傷病假", "is_paid": True},
]


def seed_statutory_leave_types(apps, schema_editor):
    LeaveType = apps.get_model("leave", "LeaveType")
    for entry in STATUTORY_LEAVE_TYPES:
        LeaveType.objects.get_or_create(
            code=entry["code"],
            defaults={"name": entry["name"], "is_paid": entry["is_paid"], "requires_approval": True},
        )


def remove_statutory_leave_types(apps, schema_editor):
    LeaveType = apps.get_model("leave", "LeaveType")
    LeaveType.objects.filter(code__in=[entry["code"] for entry in STATUTORY_LEAVE_TYPES]).delete()


class Migration(migrations.Migration):
    dependencies = [
        ("leave", "0004_alter_leavetype_options"),
    ]

    operations = [
        migrations.RunPython(seed_statutory_leave_types, remove_statutory_leave_types),
    ]

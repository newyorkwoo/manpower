from django.db import migrations, models


def backfill_national_id_index(apps, schema_editor):
    from apps.common.blind_index import compute_blind_index

    Employee = apps.get_model('employees', 'Employee')
    for employee in Employee.objects.all():
        employee.national_id_index = compute_blind_index(employee.national_id)
        employee.save(update_fields=['national_id_index'])


def noop_reverse(apps, schema_editor):
    pass


class Migration(migrations.Migration):

    dependencies = [
        ('employees', '0004_alter_employee_options_alter_employee_created_at_and_more'),
    ]

    operations = [
        migrations.AddField(
            model_name='employee',
            name='national_id_index',
            field=models.CharField(
                editable=False, max_length=64, null=True, verbose_name='身分證字號盲索引'
            ),
        ),
        migrations.RunPython(backfill_national_id_index, noop_reverse),
        migrations.AlterField(
            model_name='employee',
            name='national_id_index',
            field=models.CharField(editable=False, max_length=64, unique=True, verbose_name='身分證字號盲索引'),
        ),
    ]

import datetime

from django.db import migrations, models
from django.db.models import F, Q


class Migration(migrations.Migration):

    dependencies = [
        ('organizations', '0003_alter_department_options_alter_jobgroup_options_and_more'),
    ]

    operations = [
        migrations.AddField(
            model_name='jobgroup',
            name='effective_from',
            field=models.DateField(default=datetime.date(2020, 1, 1), verbose_name='生效日'),
            preserve_default=False,
        ),
        migrations.AddField(
            model_name='jobgroup',
            name='effective_to',
            field=models.DateField(blank=True, null=True, verbose_name='失效日'),
        ),
        migrations.AddConstraint(
            model_name='jobgroup',
            constraint=models.CheckConstraint(
                condition=Q(effective_to__isnull=True) | Q(effective_to__gte=F('effective_from')),
                name='organizations_jobgroup_effective_to_gte_effective_from',
            ),
        ),
    ]

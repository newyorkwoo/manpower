import uuid

from django.db import models
from django.db.models import F, Q
from django.utils import timezone


class UUIDModel(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)

    class Meta:
        abstract = True


class TimeStampedModel(models.Model):
    created_at = models.DateTimeField("建立時間", auto_now_add=True)
    updated_at = models.DateTimeField("更新時間", auto_now=True)

    class Meta:
        abstract = True


class EffectiveDateQuerySet(models.QuerySet):
    def active(self, as_of=None):
        as_of = as_of or timezone.now().date()
        return self.filter(
            Q(effective_from__lte=as_of)
            & (Q(effective_to__isnull=True) | Q(effective_to__gte=as_of))
        )


class EffectiveDateModel(UUIDModel, TimeStampedModel):
    effective_from = models.DateField("生效日")
    effective_to = models.DateField("失效日", null=True, blank=True)

    objects = EffectiveDateQuerySet.as_manager()

    class Meta:
        abstract = True
        constraints = [
            models.CheckConstraint(
                condition=Q(effective_to__isnull=True) | Q(effective_to__gte=F("effective_from")),
                name="%(app_label)s_%(class)s_effective_to_gte_effective_from",
            )
        ]

import factory
from django.contrib.contenttypes.models import ContentType

from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory


class AuditLogFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = AuditLog

    action_type = ActionType.MANUAL_PUNCH_CORRECTION
    reason = factory.Faker("sentence")

    @factory.lazy_attribute
    def content_type(self):
        return ContentType.objects.get_for_model(EmployeeFactory._meta.model)

    @factory.lazy_attribute
    def object_id(self):
        return EmployeeFactory().pk

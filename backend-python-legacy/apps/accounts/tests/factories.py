import datetime

import factory

from apps.accounts.models import Role, RoleAssignment, ScopeType, User


class UserFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = User

    employee_no = factory.Sequence(lambda n: f"U{n:05d}")


class RoleAssignmentFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = RoleAssignment

    user = factory.SubFactory(UserFactory)
    role = Role.EMPLOYEE
    scope_type = ScopeType.SELF
    effective_from = datetime.date(2024, 1, 1)

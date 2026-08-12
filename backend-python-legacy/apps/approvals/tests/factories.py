import datetime

import factory

from apps.accounts.tests.factories import UserFactory
from apps.approvals.models import ApproverDelegation


class ApproverDelegationFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = ApproverDelegation

    delegator = factory.SubFactory(UserFactory)
    delegate = factory.SubFactory(UserFactory)
    effective_from = datetime.date(2024, 1, 1)

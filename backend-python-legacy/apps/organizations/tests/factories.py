import datetime

import factory

from apps.organizations.models import Department, JobGroup, LegalEntity


class LegalEntityFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = LegalEntity

    code = factory.Sequence(lambda n: f"LE{n:03d}")
    name = factory.Faker("company")
    tax_id = factory.Sequence(lambda n: f"{n:08d}")
    effective_from = datetime.date(2020, 1, 1)


class DepartmentFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Department

    legal_entity = factory.SubFactory(LegalEntityFactory)
    code = factory.Sequence(lambda n: f"DEPT{n:03d}")
    name = factory.Faker("word")
    effective_from = datetime.date(2020, 1, 1)


class JobGroupFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = JobGroup

    code = factory.Sequence(lambda n: f"JG{n:03d}")
    name = factory.Faker("job")
    effective_from = datetime.date(2020, 1, 1)

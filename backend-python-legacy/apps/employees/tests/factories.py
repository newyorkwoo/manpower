import datetime

import factory

from apps.employees.models import Employee
from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory


class EmployeeFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = Employee

    employee_no = factory.Sequence(lambda n: f"E{n:05d}")
    legal_entity = factory.SubFactory(LegalEntityFactory)
    department = factory.SubFactory(DepartmentFactory)
    name = factory.Faker("name")
    national_id = factory.Sequence(lambda n: f"A{n:09d}")
    hire_date = datetime.date(2023, 1, 1)

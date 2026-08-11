import datetime

import pytest
from django.db import IntegrityError, transaction

from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory


@pytest.mark.django_db
def test_department_unique_code_within_legal_entity():
    legal_entity = LegalEntityFactory()
    DepartmentFactory(legal_entity=legal_entity, code="DUPLICATE")

    with pytest.raises(IntegrityError), transaction.atomic():
        DepartmentFactory(legal_entity=legal_entity, code="DUPLICATE")


@pytest.mark.django_db
def test_department_same_code_allowed_across_legal_entities():
    dept_a = DepartmentFactory(code="SHARED")
    dept_b = DepartmentFactory(code="SHARED")

    assert dept_a.legal_entity != dept_b.legal_entity


@pytest.mark.django_db
def test_effective_date_active_manager_filters_expired_records():
    LegalEntityFactory(
        code="EXPIRED",
        effective_from=datetime.date(2020, 1, 1),
        effective_to=datetime.date(2021, 1, 1),
    )
    active = LegalEntityFactory(
        code="ACTIVE",
        effective_from=datetime.date(2020, 1, 1),
        effective_to=None,
    )

    result = list(active.__class__.objects.active(as_of=datetime.date(2024, 1, 1)))

    assert result == [active]


@pytest.mark.django_db
def test_effective_to_before_effective_from_violates_constraint():
    with pytest.raises(IntegrityError), transaction.atomic():
        LegalEntityFactory(
            effective_from=datetime.date(2024, 1, 1),
            effective_to=datetime.date(2023, 1, 1),
        )

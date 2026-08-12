import pytest

from apps.accounts.tests.factories import UserFactory
from apps.approvals.resolvers import ApprovalResolutionError, resolve_escalation_chain
from apps.approvals.tests.factories import ApproverDelegationFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory


@pytest.mark.django_db
def test_resolve_escalation_chain_single_level_matches_legacy_behavior():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)

    chain = resolve_escalation_chain(employee, max_levels=1)

    assert chain == [(manager_user, None)]


@pytest.mark.django_db
def test_resolve_escalation_chain_walks_up_two_levels():
    top_manager_user = UserFactory()
    top_manager_employee = EmployeeFactory(user=top_manager_user)
    top_department = DepartmentFactory(manager=top_manager_employee)

    mid_manager_user = UserFactory()
    mid_manager_employee = EmployeeFactory(user=mid_manager_user)
    mid_department = DepartmentFactory(manager=mid_manager_employee, parent=top_department)

    employee = EmployeeFactory(department=mid_department)

    chain = resolve_escalation_chain(employee, max_levels=2)

    assert chain == [(mid_manager_user, None), (top_manager_user, None)]


@pytest.mark.django_db
def test_resolve_escalation_chain_stops_early_when_org_chain_shorter_than_max_levels():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)  # 沒有上層部門
    employee = EmployeeFactory(department=department)

    chain = resolve_escalation_chain(employee, max_levels=5)

    assert chain == [(manager_user, None)]


@pytest.mark.django_db
def test_resolve_escalation_chain_stops_when_same_manager_repeats():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    top_department = DepartmentFactory(manager=manager_employee)
    mid_department = DepartmentFactory(manager=manager_employee, parent=top_department)  # 同一人身兼兩層主管
    employee = EmployeeFactory(department=mid_department)

    chain = resolve_escalation_chain(employee, max_levels=3)

    assert chain == [(manager_user, None)]


@pytest.mark.django_db
def test_resolve_escalation_chain_raises_when_no_manager_at_all():
    department = DepartmentFactory(manager=None)
    employee = EmployeeFactory(department=department)

    with pytest.raises(ApprovalResolutionError):
        resolve_escalation_chain(employee, max_levels=2)


@pytest.mark.django_db
def test_resolve_escalation_chain_applies_delegation_per_level():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    delegation = ApproverDelegationFactory(delegator=manager_user)

    chain = resolve_escalation_chain(employee, max_levels=1)

    assert chain == [(delegation.delegate, manager_user)]

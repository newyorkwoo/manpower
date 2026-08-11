import pytest

from apps.organizations.models import Department
from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory


@pytest.mark.django_db
def test_subtree_ids_includes_root_and_all_descendants():
    legal_entity = LegalEntityFactory()
    root = DepartmentFactory(legal_entity=legal_entity, code="ROOT")
    child = DepartmentFactory(legal_entity=legal_entity, code="CHILD", parent=root)
    grandchild = DepartmentFactory(legal_entity=legal_entity, code="GRANDCHILD", parent=child)
    unrelated = DepartmentFactory(legal_entity=legal_entity, code="UNRELATED")

    ids = set(Department.objects.subtree_ids(root.id))

    assert ids == {root.id, child.id, grandchild.id}
    assert unrelated.id not in ids


@pytest.mark.django_db
def test_subtree_ids_of_leaf_returns_only_itself():
    legal_entity = LegalEntityFactory()
    root = DepartmentFactory(legal_entity=legal_entity, code="ROOT2")
    leaf = DepartmentFactory(legal_entity=legal_entity, code="LEAF", parent=root)

    ids = set(Department.objects.subtree_ids(leaf.id))

    assert ids == {leaf.id}

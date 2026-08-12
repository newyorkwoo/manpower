import pytest
from rest_framework.test import APIRequestFactory

from apps.accounts.models import User
from apps.accounts.tests.factories import UserFactory
from apps.common.viewsets import ScopedModelViewSet


def _users_visible_to_self(user, as_of=None):
    return User.objects.filter(pk=user.pk)


class _SelfScopedUserViewSet(ScopedModelViewSet):
    scope_selector = staticmethod(_users_visible_to_self)


class _MissingSelectorViewSet(ScopedModelViewSet):
    pass


@pytest.mark.django_db
def test_get_queryset_applies_scope_selector():
    user = UserFactory()
    UserFactory()  # 另一個使用者，不應出現在結果中

    view = _SelfScopedUserViewSet()
    view.request = APIRequestFactory().get("/")
    view.request.user = user

    assert list(view.get_queryset()) == [user]


def test_missing_scope_selector_raises_assertion_error():
    view = _MissingSelectorViewSet()

    with pytest.raises(AssertionError):
        view.get_scope_selector()

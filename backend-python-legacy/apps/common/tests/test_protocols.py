from apps.common.protocols import Approvable


class _ConformingApprovable:
    employee = None

    def on_approved(self, actor=None):
        pass

    def on_rejected(self, actor=None):
        pass

    @property
    def approval_summary(self):
        return "fake"

    @property
    def approval_levels_required(self):
        return 1


class _MissingMethods:
    employee = None


def test_conforming_object_satisfies_approvable_protocol():
    assert isinstance(_ConformingApprovable(), Approvable)


def test_object_missing_methods_does_not_satisfy_protocol():
    assert not isinstance(_MissingMethods(), Approvable)

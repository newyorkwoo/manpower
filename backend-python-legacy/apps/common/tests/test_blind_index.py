from django.test import override_settings

from apps.common.blind_index import compute_blind_index


@override_settings(BLIND_INDEX_KEY="test-key")
def test_compute_blind_index_is_deterministic():
    assert compute_blind_index("A123456789") == compute_blind_index("A123456789")


@override_settings(BLIND_INDEX_KEY="test-key")
def test_compute_blind_index_differs_for_different_values():
    assert compute_blind_index("A123456789") != compute_blind_index("B123456789")


def test_compute_blind_index_differs_by_key():
    with override_settings(BLIND_INDEX_KEY="key-one"):
        first = compute_blind_index("A123456789")
    with override_settings(BLIND_INDEX_KEY="key-two"):
        second = compute_blind_index("A123456789")
    assert first != second

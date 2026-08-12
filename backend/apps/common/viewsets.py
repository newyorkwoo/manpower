"""共用 DRF ViewSet 基底：把「必須通過身分驗證」與「queryset 必須經過角色/資料範圍過濾」
兩件事綁在一起，宣告式地強制要求，取代過去每個 viewset 各自呼叫 selector 函式、
容易漏掉的作法（EmployeeViewSet 過去完全沒設 permission_classes，純靠 selector
回傳空集合這個巧合擋掉未授權存取）。"""

from __future__ import annotations

from rest_framework import viewsets
from rest_framework.permissions import IsAuthenticated


class ScopedQuerysetMixin:
    """子類別必須設定 `scope_selector`，指向對應 app 的 selectors.py 裡
    簽章為 `(user, as_of=None) -> QuerySet` 的函式。

    注意：`scope_selector` 要用 `staticmethod` 包起來再指派為 class attribute
    （例如 `scope_selector = staticmethod(visible_employees_queryset)`），
    否則 Python 會把它當成一般的 instance method，存取時自動把 `self`
    綁進第一個參數，導致呼叫時把 ViewSet 實例當成 user 傳進去。
    """

    permission_classes = [IsAuthenticated]
    scope_selector = None
    select_related_fields: tuple[str, ...] = ()
    prefetch_related_fields: tuple[str, ...] = ()

    def get_scope_selector(self):
        assert self.scope_selector is not None, (
            f"{type(self).__name__} 必須設定 scope_selector，否則 queryset 不會經過"
            "角色/資料範圍過濾（會意外對所有已登入使用者開放全部資料）。"
        )
        return self.scope_selector

    def get_queryset(self):
        selector = self.get_scope_selector()
        queryset = selector(self.request.user)
        if self.select_related_fields:
            queryset = queryset.select_related(*self.select_related_fields)
        if self.prefetch_related_fields:
            queryset = queryset.prefetch_related(*self.prefetch_related_fields)
        return queryset


class ScopedModelViewSet(ScopedQuerysetMixin, viewsets.ModelViewSet):
    """可讀寫、依角色/資料範圍過濾的 ViewSet 基底。"""


class ScopedReadOnlyModelViewSet(ScopedQuerysetMixin, viewsets.ReadOnlyModelViewSet):
    """唯讀、依角色/資料範圍過濾的 ViewSet 基底。"""

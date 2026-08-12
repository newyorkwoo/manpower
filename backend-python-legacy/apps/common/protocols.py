"""跨 app 共用的正式介面（Protocol），取代原本純靠 duck typing、沒有型別保證的隱性契約。"""

from __future__ import annotations

from typing import TYPE_CHECKING, Protocol, runtime_checkable

if TYPE_CHECKING:
    from apps.accounts.models import User
    from apps.employees.models import Employee


@runtime_checkable
class Approvable(Protocol):
    """簽核引擎（apps.approvals）操作的目標物件必須遵守的契約。

    現有三個實作者：attendance.PunchCorrectionRequest、leave.LeaveRequest、
    leave.OvertimeRequest。過去這個契約完全靠命名慣例維持，方法名稱打錯只會在
    核准/駁回當下才炸出 AttributeError；改用 runtime_checkable Protocol 後，
    apps.approvals.services 在流程一開始建立 ApprovalFlow 時就能
    `assert isinstance(target, Approvable)`，讓型別不符提前到流程建立當下爆炸。
    """

    employee: "Employee"

    def on_approved(self, actor: "User | None" = None) -> None: ...

    def on_rejected(self, actor: "User | None" = None) -> None: ...

    @property
    def approval_summary(self) -> str: ...

    @property
    def approval_levels_required(self) -> int:
        """需要走幾層簽核（部門主管 → 更高層主管逐級升級）。預設 1 層，
        維持過去單步簽核的行為；個別可簽核類型可覆寫此屬性要求多層。"""
        ...

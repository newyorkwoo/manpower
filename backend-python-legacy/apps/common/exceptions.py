"""跨 app 邊界拋出、預期由呼叫端（通常是 DRF view/serializer）轉換成使用者看得懂
的錯誤（如 400 ValidationError）的業務規則例外基底類別。

例如 apps.approvals.services.advance_approval_flow 呼叫 target.on_approved()
時，不同的可簽核類型（LeaveRequest、PunchCorrectionRequest…）可能各自拋出不同的
業務規則例外（餘額不足、範圍驗證失敗），但 approvals app 刻意不認識這些具體類型
（見 apps.approvals docstring）。只要這些例外都繼承 DomainValidationError，
approvals/views.py 就能用同一段 except 邏輯統一轉換，不需要 import 每個
可能拋出例外的 app。
"""


class DomainValidationError(Exception):
    detail: str | dict

    def __init__(self, detail):
        self.detail = detail
        super().__init__(str(detail))

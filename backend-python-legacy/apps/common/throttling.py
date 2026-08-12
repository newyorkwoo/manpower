"""窄範圍套用的 DRF 節流設定。

刻意不使用全域 DEFAULT_THROTTLE_CLASSES——django-axes 已經在 AUTHENTICATION_BACKENDS
層級涵蓋登入端點（Django Admin 與 /api/auth/token/ 共用同一套鎖定狀態）的暴力破解
防護，對所有讀取端點都套用節流反而會誤傷主管密集查詢的合法使用情境。這裡只對
兩類端點窄範圍套用：

- 登入/MFA 相關端點（scope="auth-token"）：作為 axes 之外的第二層防線。
- 報表批次匯出端點（scope="data-export"）：一個被入侵的主管帳號一次匯出大量
  員工資料的風險，高於一般自助查詢個人資料的情境，值得額外節流。

用法：在對應的 APIView/ViewSet 上設定
    throttle_classes = [ScopedRateThrottle]
    throttle_scope = "auth-token"  # 或 "data-export"
速率門檻集中定義在 REST_FRAMEWORK["DEFAULT_THROTTLE_RATES"]（見 config/settings/base.py）。
"""

from rest_framework.throttling import ScopedRateThrottle

__all__ = ["ScopedRateThrottle"]

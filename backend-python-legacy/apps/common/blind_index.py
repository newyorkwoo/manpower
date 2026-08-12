"""加密欄位的盲索引（blind index）計算。

apps.common.fields 的加密欄位使用 Fernet，密文非確定性（同一明文每次加密結果
都不同），因此無法直接在密文欄位上做唯一性約束或等值查詢——這是 Employee.national_id
過去完全沒有唯一性檢查的根本原因。這個函式用另一把獨立金鑰
（settings.BLIND_INDEX_KEY，刻意與 FIELD_ENCRYPTION_KEY 分開：兩把金鑰的輪替時機
與流程不同，混用同一把金鑰會讓輪替其中一個用途時被迫連動影響另一個，見 rewrite
計畫「明確不做的事」關於金鑰輪替的說明）算出確定性摘要，存進一個獨立、不加密的
index 欄位，在該欄位上做 unique=True／等值查詢即可，而不必解密整份資料表逐筆比對。
"""

from __future__ import annotations

import hashlib
import hmac

from django.conf import settings


def compute_blind_index(value: str) -> str:
    key = settings.BLIND_INDEX_KEY.encode()
    return hmac.new(key, value.encode(), hashlib.sha256).hexdigest()

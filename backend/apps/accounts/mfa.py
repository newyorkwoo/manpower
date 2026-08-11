import base64
import io

import pyotp
import qrcode

ISSUER_NAME = "Manpower 出勤系統"


def generate_secret():
    return pyotp.random_base32()


def provisioning_uri(user, secret):
    return pyotp.TOTP(secret).provisioning_uri(name=user.employee_no, issuer_name=ISSUER_NAME)


def qr_code_data_uri(data):
    # 未安裝 Pillow 時 qrcode 預設走 PyPNGImage 後端，其 save() 一律輸出 PNG、不接受 format 參數
    image = qrcode.make(data)
    buffer = io.BytesIO()
    image.save(buffer)
    encoded = base64.b64encode(buffer.getvalue()).decode()
    return f"data:image/png;base64,{encoded}"


def verify_totp(user, code):
    if not user.mfa_secret or not code:
        return False
    return pyotp.TOTP(user.mfa_secret).verify(code, valid_window=1)

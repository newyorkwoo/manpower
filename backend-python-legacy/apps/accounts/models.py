import uuid

from django.contrib.auth.base_user import AbstractBaseUser
from django.contrib.auth.models import PermissionsMixin
from django.db import models

from django.db.models import Q

from apps.accounts.managers import UserManager
from apps.common.fields import EncryptedCharField
from apps.common.models import EffectiveDateModel

# 個資蒐集告知事項目前的版本；內容有實質變更時遞增，並清空使用者既有的
# ack 紀錄以強制重新閱讀同意（見 apps.accounts.views.privacy_notice_ack）。
PRIVACY_NOTICE_VERSION = "2026-08-09"


class User(AbstractBaseUser, PermissionsMixin):
    """登入帳號。與 employees.Employee（HR 主檔）分離：HR 可以先建立員工主檔，
    帳號晚點才開通；employee_no 在帳號建立時從 Employee 主檔複製過來。"""

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    employee_no = models.CharField("員工編號（登入帳號）", max_length=32, unique=True)
    is_active = models.BooleanField("帳號啟用中", default=True)
    is_staff = models.BooleanField("後台管理權限", default=False)
    date_joined = models.DateTimeField("建立時間", auto_now_add=True)

    # 個資蒐集告知事項的同意紀錄（個資法 §8、§9）
    privacy_notice_ack_version = models.CharField("已同意之告知事項版本", max_length=20, blank=True, default="")
    privacy_notice_ack_at = models.DateTimeField("同意時間", null=True, blank=True)

    # TOTP 多因子驗證（見落差分析 F-2）；secret 於啟用前即產生但 mfa_enabled 為 False，
    # 直到使用者輸入一次正確驗證碼確認裝置已成功設定才生效。
    mfa_secret = EncryptedCharField("多因子驗證金鑰", max_length=64, blank=True, default="")
    mfa_enabled = models.BooleanField("已啟用多因子驗證", default=False)

    objects = UserManager()

    USERNAME_FIELD = "employee_no"
    REQUIRED_FIELDS = []

    class Meta:
        db_table = "accounts_user"
        verbose_name = "使用者帳號"
        verbose_name_plural = "使用者帳號"

    def __str__(self):
        return self.employee_no


class Role(models.TextChoices):
    SUPER_ADMIN = "SUPER_ADMIN", "最高管理者"
    SYSTEM_ADMIN = "SYSTEM_ADMIN", "系統管理者"
    DEPT_MANAGER = "DEPT_MANAGER", "部門主管"
    EMPLOYEE = "EMPLOYEE", "一般員工"


class ScopeType(models.TextChoices):
    COMPANY_WIDE = "COMPANY_WIDE", "全公司"
    LEGAL_ENTITY = "LEGAL_ENTITY", "法人"
    DEPARTMENT = "DEPARTMENT", "部門"
    SELF = "SELF", "本人"


class RoleAssignment(EffectiveDateModel):
    """角色 + 資料範圍授權。是否生效一律用 effective_from/effective_to 於查詢時計算
    （見 EffectiveDateModel.active()），離職/調職只要停用或縮短授權區間即自動失效，
    不需背景 job 維護額外的 is_active flag。"""

    user = models.ForeignKey(
        "accounts.User", on_delete=models.CASCADE, related_name="role_assignments", verbose_name="使用者"
    )
    role = models.CharField("角色", max_length=16, choices=Role.choices)
    scope_type = models.CharField("資料範圍", max_length=16, choices=ScopeType.choices)
    legal_entity = models.ForeignKey(
        "organizations.LegalEntity",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
        related_name="role_assignments",
        verbose_name="法人（資料範圍為法人時填寫）",
    )
    department = models.ForeignKey(
        "organizations.Department",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
        related_name="role_assignments",
        verbose_name="部門（資料範圍為部門時填寫）",
    )
    granted_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="授權人"
    )
    granted_at = models.DateTimeField("授權時間", auto_now_add=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "角色指派"
        verbose_name_plural = "角色指派"
        # scope_type 與 legal_entity/department 該填哪個欄位過去只靠慣例維持，
        # 沒有 DB 層級約束（對照 locations.Location 的圍籬 XOR 約束、
        # locations.LocationGroupPermission 的 department/job_group XOR 約束都有
        # 對應的 CheckConstraint）。這裡補齊同樣等級的完整性防線。
        constraints = EffectiveDateModel.Meta.constraints + [
            models.CheckConstraint(
                condition=(
                    Q(scope_type=ScopeType.COMPANY_WIDE, legal_entity__isnull=True, department__isnull=True)
                    | Q(scope_type=ScopeType.LEGAL_ENTITY, legal_entity__isnull=False, department__isnull=True)
                    | Q(scope_type=ScopeType.DEPARTMENT, legal_entity__isnull=True, department__isnull=False)
                    | Q(scope_type=ScopeType.SELF, legal_entity__isnull=True, department__isnull=True)
                ),
                name="accounts_roleassignment_scope_consistency",
            ),
        ]

    def __str__(self):
        return f"{self.user} - {self.role}"

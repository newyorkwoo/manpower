from django.db import connection, models

from apps.common.models import EffectiveDateModel, EffectiveDateQuerySet


class LegalEntity(EffectiveDateModel):
    code = models.CharField("代碼", max_length=32, unique=True)
    name = models.CharField("名稱", max_length=255)
    tax_id = models.CharField("統一編號", max_length=8)
    labor_insurance_unit_code = models.CharField("投保單位代號", max_length=32, blank=True)
    address = models.CharField("地址", max_length=255, blank=True)
    is_active = models.BooleanField("啟用中", default=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "法人"
        verbose_name_plural = "法人"

    def __str__(self):
        return f"{self.code} {self.name}"


class DepartmentQuerySet(EffectiveDateQuerySet):
    def subtree_ids(self, department_id):
        """department_id 及其所有轄下部門（遞迴）的 id 清單，供部門主管資料範圍過濾使用。"""
        table = self.model._meta.db_table
        with connection.cursor() as cursor:
            cursor.execute(
                f"""
                WITH RECURSIVE subtree AS (
                    SELECT id, parent_id FROM {table} WHERE id = %s
                    UNION ALL
                    SELECT d.id, d.parent_id FROM {table} d
                    INNER JOIN subtree s ON d.parent_id = s.id
                )
                SELECT id FROM subtree
                """,
                [str(department_id)],
            )
            return [row[0] for row in cursor.fetchall()]


class Department(EffectiveDateModel):
    legal_entity = models.ForeignKey(
        LegalEntity, on_delete=models.PROTECT, related_name="departments", verbose_name="所屬法人"
    )
    code = models.CharField("代碼", max_length=32)
    name = models.CharField("名稱", max_length=255)
    parent = models.ForeignKey(
        "self", on_delete=models.PROTECT, null=True, blank=True, related_name="children", verbose_name="上層部門"
    )
    manager = models.ForeignKey(
        "employees.Employee",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="managed_departments",
        verbose_name="部門主管",
    )
    is_active = models.BooleanField("啟用中", default=True)

    objects = DepartmentQuerySet.as_manager()

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "部門"
        verbose_name_plural = "部門"
        constraints = EffectiveDateModel.Meta.constraints + [
            models.UniqueConstraint(fields=["legal_entity", "code"], name="organizations_department_unique_code"),
        ]

    def __str__(self):
        return f"{self.code} {self.name}"


class JobGroup(EffectiveDateModel):
    """過去是 UUIDModel+TimeStampedModel（沒有 effective_from/to），與
    LegalEntity/Department/Location 等其餘可被角色範圍或地點授權引用的主檔
    採用不同的時間建模方式，屬於不一致的技術債。改為 EffectiveDateModel，
    讓職務群組也能比照其他主檔用日期區間表示生效/失效，而不需要額外的
    is_active 之外的欄位。"""

    code = models.CharField("代碼", max_length=32, unique=True)
    name = models.CharField("名稱", max_length=255)
    description = models.TextField("說明", blank=True)
    is_active = models.BooleanField("啟用中", default=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "職務群組"
        verbose_name_plural = "職務群組"

    def __str__(self):
        return f"{self.code} {self.name}"

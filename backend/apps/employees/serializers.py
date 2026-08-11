from rest_framework import serializers

from apps.employees.models import Employee


class EmployeeSerializer(serializers.ModelSerializer):
    class Meta:
        model = Employee
        # national_id 刻意不列入：PII 欄位目前不透過 API 回傳明文，
        # 之後若真的需要用途明確、有授權控管的存取管道再另外設計。
        fields = [
            "id",
            "employee_no",
            "name",
            "legal_entity",
            "department",
            "job_group",
            "manager",
            "hire_date",
            "termination_date",
            "employment_status",
            "is_active",
        ]

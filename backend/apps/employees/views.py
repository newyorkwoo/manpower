from rest_framework.viewsets import ReadOnlyModelViewSet

from apps.accounts.selectors import visible_employees_queryset
from apps.employees.serializers import EmployeeSerializer


class EmployeeViewSet(ReadOnlyModelViewSet):
    serializer_class = EmployeeSerializer

    def get_queryset(self):
        return visible_employees_queryset(self.request.user).select_related(
            "legal_entity", "department", "job_group", "manager"
        )

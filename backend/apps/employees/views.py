from apps.accounts.selectors import visible_employees_queryset
from apps.common.viewsets import ScopedReadOnlyModelViewSet
from apps.employees.serializers import EmployeeSerializer


class EmployeeViewSet(ScopedReadOnlyModelViewSet):
    serializer_class = EmployeeSerializer
    scope_selector = staticmethod(visible_employees_queryset)
    select_related_fields = ("legal_entity", "department", "job_group", "manager")

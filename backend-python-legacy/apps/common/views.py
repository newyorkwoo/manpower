from django.contrib.auth import get_user_model
from rest_framework.decorators import api_view, permission_classes
from rest_framework.permissions import AllowAny
from rest_framework.response import Response


@api_view(["GET"])
@permission_classes([AllowAny])
def health(request):
    user_count = get_user_model().objects.count()
    return Response({"status": "ok", "db": True, "user_count": user_count})

from rest_framework.pagination import PageNumberPagination


class StandardPageNumberPagination(PageNumberPagination):
    """明確定義的共用分頁類別，取代直接在 settings 用字串路徑指定
    rest_framework.pagination.PageNumberPagination——往後要調整分頁大小上限、
    開放 page_size 查詢參數，只需要改這一個類別。"""

    page_size = 25
    page_size_query_param = "page_size"
    max_page_size = 200

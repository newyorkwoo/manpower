import csv

from django.http import HttpResponse


def csv_response(filename, header, rows):
    """統一的報表 CSV 輸出：加 UTF-8 BOM 讓 Excel（尤其 Windows 版）開啟時中文不會亂碼。"""
    response = HttpResponse(content_type="text/csv")
    response["Content-Disposition"] = f'attachment; filename="{filename}"'
    response.write("﻿")
    writer = csv.writer(response)
    writer.writerow(header)
    writer.writerows(rows)
    return response

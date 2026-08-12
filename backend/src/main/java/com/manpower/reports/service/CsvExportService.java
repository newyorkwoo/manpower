package com.manpower.reports.service;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.stereotype.Service;

/** UTF-8 BOM prefix so Excel (still the overwhelmingly common consumer of these exports) renders Chinese text correctly instead of mojibake. */
@Service
public class CsvExportService {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    public void write(HttpServletResponse response, String filename, List<String> header, List<List<String>> rows) {
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        try {
            response.getOutputStream().write(UTF8_BOM);
            var writer = new java.io.OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
            writer.write(String.join(",", escapeAll(header)));
            writer.write("\r\n");
            for (List<String> row : rows) {
                writer.write(String.join(",", escapeAll(row)));
                writer.write("\r\n");
            }
            writer.flush();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private List<String> escapeAll(List<String> values) {
        return values.stream().map(this::escape).toList();
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

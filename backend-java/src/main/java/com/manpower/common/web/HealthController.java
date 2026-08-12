package com.manpower.common.web;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        try (var connection = dataSource.getConnection()) {
            body.put("db", connection.isValid(2) ? "ok" : "unreachable");
        } catch (Exception e) {
            body.put("db", "unreachable");
        }
        return body;
    }
}

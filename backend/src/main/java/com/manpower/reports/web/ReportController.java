package com.manpower.reports.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.reports.dto.DailyAttendanceRow;
import com.manpower.reports.dto.LeaveBalanceRow;
import com.manpower.reports.dto.MonthlyAttendanceRow;
import com.manpower.reports.dto.OvertimePayrollRow;
import com.manpower.reports.service.CsvExportService;
import com.manpower.reports.service.DataExportRateLimitExceededException;
import com.manpower.reports.service.DataExportRateLimiter;
import com.manpower.reports.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/**
 * Every method returns {@code void} and writes the response directly rather than
 * returning a body for Spring to serialize: the same endpoint either streams a CSV
 * file or writes JSON depending on {@code ?export=csv}, and committing the response
 * twice (once manually for CSV, once via Spring's automatic message conversion for a
 * returned object) would corrupt it.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    /** Keeps buildDailyAttendanceRows's unpaginated in-memory aggregation over a bounded window -- a bit over a quarter. */
    private static final int MAX_DAILY_ATTENDANCE_RANGE_DAYS = 92;

    private final ReportService reportService;
    private final CsvExportService csvExportService;
    private final DataExportRateLimiter dataExportRateLimiter;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public ReportController(
            ReportService reportService,
            CsvExportService csvExportService,
            DataExportRateLimiter dataExportRateLimiter,
            RoleGuard roleGuard,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper) {
        this.reportService = reportService;
        this.csvExportService = csvExportService;
        this.dataExportRateLimiter = dataExportRateLimiter;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/daily-attendance")
    public void dailyAttendance(
            @RequestParam String startDate, @RequestParam String endDate,
            @RequestParam(required = false) String export, HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws IOException {
        roleGuard.requireManager();
        UUID actorId = currentUserService.requireCurrentUserId();
        LocalDate start = parseReportDate(startDate);
        LocalDate end = parseReportDate(endDate);
        if (end.isBefore(start)) {
            throw new DomainValidationException("結束日期不可早於開始日期。");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_DAILY_ATTENDANCE_RANGE_DAYS) {
            throw new DomainValidationException("查詢區間過長，請縮小在 %d 天以內。".formatted(MAX_DAILY_ATTENDANCE_RANGE_DAYS));
        }
        List<DailyAttendanceRow> rows = reportService.buildDailyAttendanceRows(actorId, start, end);

        if ("csv".equals(export)) {
            dataExportRateLimiter.checkAndRecord(actorId);
            reportService.recordReportExport(
                    actorId, "每日出勤報表", rows.size(), Map.of("startDate", startDate, "endDate", endDate), httpRequest);
            csvExportService.write(
                    httpResponse, "daily-attendance-%s-%s.csv".formatted(startDate, endDate),
                    List.of("員工編號", "姓名", "部門", "日期", "上班時間", "下班時間", "工時", "異常次數"),
                    rows.stream().map(r -> List.of(
                            r.employeeNo(), r.name(), r.department(), r.date().toString(),
                            r.clockInTime() == null ? "" : r.clockInTime().toString(),
                            r.clockOutTime() == null ? "" : r.clockOutTime().toString(),
                            r.workedHours() == null ? "" : r.workedHours().toString(),
                            String.valueOf(r.anomalyCount())))
                            .toList());
            return;
        }
        writeJson(httpResponse, Map.of("startDate", startDate, "endDate", endDate, "results", rows));
    }

    @GetMapping("/monthly-attendance")
    public void monthlyAttendance(
            @RequestParam int year, @RequestParam int month,
            @RequestParam(required = false) String export, HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws IOException {
        roleGuard.requireManager();
        UUID actorId = currentUserService.requireCurrentUserId();
        List<MonthlyAttendanceRow> rows = reportService.buildMonthlyAttendanceRows(actorId, year, month);

        if ("csv".equals(export)) {
            dataExportRateLimiter.checkAndRecord(actorId);
            reportService.recordReportExport(actorId, "月度出勤報表", rows.size(), Map.of("year", year, "month", month), httpRequest);
            csvExportService.write(
                    httpResponse, "monthly-attendance-%d-%02d.csv".formatted(year, month),
                    List.of("員工編號", "姓名", "部門", "出勤天數", "異常次數", "加班時數", "請假天數"),
                    rows.stream().map(r -> List.of(
                            r.employeeNo(), r.name(), r.department(), String.valueOf(r.workDays()),
                            String.valueOf(r.anomalyCount()), r.overtimeHours().toString(), r.leaveDays().toString()))
                            .toList());
            return;
        }
        writeJson(httpResponse, Map.of("year", year, "month", month, "results", rows));
    }

    @GetMapping("/overtime-payroll")
    public void overtimePayroll(
            @RequestParam int year, @RequestParam int month,
            @RequestParam(required = false) String export, HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws IOException {
        roleGuard.requireManager();
        UUID actorId = currentUserService.requireCurrentUserId();
        List<OvertimePayrollRow> rows = reportService.buildOvertimePayrollRows(actorId, year, month);

        if ("csv".equals(export)) {
            dataExportRateLimiter.checkAndRecord(actorId);
            reportService.recordReportExport(actorId, "加班費報表", rows.size(), Map.of("year", year, "month", month), httpRequest);
            csvExportService.write(
                    httpResponse, "overtime-payroll-%d-%02d.csv".formatted(year, month),
                    List.of("員工編號", "姓名", "日期", "開始時間", "結束時間", "時數", "日別", "費率倍數"),
                    rows.stream().map(r -> List.of(
                            r.employeeNo(), r.name(), r.date().toString(), r.startTime().toString(), r.endTime().toString(),
                            r.hours().toString(), r.dayType().name(),
                            r.totalPayMultiplier() == null ? "" : r.totalPayMultiplier().toString()))
                            .toList());
            return;
        }
        writeJson(httpResponse, Map.of("year", year, "month", month, "results", rows));
    }

    @GetMapping("/leave-balances")
    public void leaveBalances(
            @RequestParam(required = false) String asOf,
            @RequestParam(required = false) String export, HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws IOException {
        roleGuard.requireManager();
        UUID actorId = currentUserService.requireCurrentUserId();
        LocalDate asOfDate = asOf == null ? LocalDate.now() : LocalDate.parse(asOf);
        List<LeaveBalanceRow> rows = reportService.buildLeaveBalanceRows(actorId, asOfDate);

        if ("csv".equals(export)) {
            dataExportRateLimiter.checkAndRecord(actorId);
            reportService.recordReportExport(actorId, "特休餘額報表", rows.size(), Map.of("asOf", asOfDate.toString()), httpRequest);
            csvExportService.write(
                    httpResponse, "leave-balances-%s.csv".formatted(asOfDate),
                    List.of("員工編號", "姓名", "假別", "期間起", "期間迄", "核發天數", "已用天數", "剩餘天數"),
                    rows.stream().map(r -> List.of(
                            r.employeeNo(), r.name(), r.leaveType(), r.periodStart().toString(), r.periodEnd().toString(),
                            r.grantedDays().toString(), r.usedDays().toString(), r.remainingDays().toString()))
                            .toList());
            return;
        }
        writeJson(httpResponse, Map.of("asOf", asOfDate.toString(), "results", rows));
    }

    private static LocalDate parseReportDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeException e) {
            throw new DomainValidationException("日期格式錯誤：" + value);
        }
    }

    private void writeJson(HttpServletResponse response, Object body) throws IOException {
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    @ExceptionHandler(DataExportRateLimitExceededException.class)
    public ProblemDetail handleRateLimit(DataExportRateLimitExceededException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }
}

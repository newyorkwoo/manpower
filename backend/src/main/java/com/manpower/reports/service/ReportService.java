package com.manpower.reports.service;

import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeVisibilityService;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import com.manpower.leave.entity.OvertimeRequestStatus;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.OvertimeRequestRepository;
import com.manpower.leave.service.LeaveRequestService;
import com.manpower.reports.dto.LeaveBalanceRow;
import com.manpower.reports.dto.MonthlyAttendanceRow;
import com.manpower.reports.dto.OvertimePayrollRow;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final PunchRecordRepository punchRecordRepository;
    private final OvertimeRequestRepository overtimeRequestRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveRequestService leaveRequestService;
    private final AuditService auditService;

    public ReportService(
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            PunchRecordRepository punchRecordRepository,
            OvertimeRequestRepository overtimeRequestRepository,
            LeaveRequestRepository leaveRequestRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            LeaveRequestService leaveRequestService,
            AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.punchRecordRepository = punchRecordRepository;
        this.overtimeRequestRepository = overtimeRequestRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.leaveRequestService = leaveRequestService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<MonthlyAttendanceRow> buildMonthlyAttendanceRows(UUID actorUserId, int year, int month) {
        List<Employee> employees = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(actorUserId, LocalDate.now()));
        List<UUID> employeeIds = employees.stream().map(Employee::getId).toList();

        Map<UUID, int[]> punchStats = new HashMap<>();
        for (Object[] row : punchRecordRepository.monthlyPunchStats(employeeIds, year, month)) {
            UUID employeeId = (UUID) row[0];
            int workDays = ((Number) row[1]).intValue();
            int anomalyCount = ((Number) row[2]).intValue();
            punchStats.put(employeeId, new int[] {workDays, anomalyCount});
        }

        Map<UUID, BigDecimal> overtimeHours = new HashMap<>();
        for (Object[] row : overtimeRequestRepository.monthlyOvertimeHours(employeeIds, OvertimeRequestStatus.APPROVED, year, month)) {
            overtimeHours.put((UUID) row[0], (BigDecimal) row[1]);
        }

        Map<UUID, BigDecimal> leaveDays = monthlyLeaveDays(employeeIds, year, month);

        return employees.stream()
                .map(e -> {
                    int[] stats = punchStats.getOrDefault(e.getId(), new int[] {0, 0});
                    return new MonthlyAttendanceRow(
                            e.getId(), e.getEmployeeNo(), e.getName(), e.getDepartment().getName(),
                            stats[0], stats[1],
                            overtimeHours.getOrDefault(e.getId(), BigDecimal.ZERO),
                            leaveDays.getOrDefault(e.getId(), BigDecimal.ZERO));
                })
                .toList();
    }

    /**
     * Fixes a known simplification: the Django project's earlier version filtered
     * purely on start_date's year/month, attributing a leave request's ENTIRE day
     * count to its start month -- a request spanning 5/30-6/2 never showed up at all
     * in June's report. This pulls every request that OVERLAPS the month at all, then
     * intersects each one against the month boundary and recomputes the day count for
     * just that overlap via LeaveRequestService.countLeaveDays (can't vectorize this in
     * SQL since working-day counting depends on the Holiday table). Approved leave
     * request volume in a reporting period is small, so the per-row Java-side
     * computation cost is acceptable.
     */
    private Map<UUID, BigDecimal> monthlyLeaveDays(List<UUID> employeeIds, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        List<LeaveRequest> overlapping =
                leaveRequestRepository.findApprovedOverlapping(employeeIds, LeaveRequestStatus.APPROVED, monthStart, monthEnd);

        Map<UUID, BigDecimal> totals = new HashMap<>();
        for (LeaveRequest leaveRequest : overlapping) {
            LocalDate overlapStart = leaveRequest.getStartDate().isAfter(monthStart) ? leaveRequest.getStartDate() : monthStart;
            LocalDate overlapEnd = leaveRequest.getEndDate().isBefore(monthEnd) ? leaveRequest.getEndDate() : monthEnd;
            int days = leaveRequestService.countLeaveDays(overlapStart, overlapEnd, leaveRequest.getEmployee().getLegalEntity().getId());
            totals.merge(leaveRequest.getEmployee().getId(), BigDecimal.valueOf(days), BigDecimal::add);
        }

        totals.replaceAll((employeeId, total) -> total.setScale(2, RoundingMode.HALF_UP));
        return totals;
    }

    @Transactional(readOnly = true)
    public List<OvertimePayrollRow> buildOvertimePayrollRows(UUID actorUserId, int year, int month) {
        List<UUID> employeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(actorUserId, LocalDate.now()))
                .stream().map(Employee::getId).toList();

        return overtimeRequestRepository.monthlyApprovedForPayroll(employeeIds, OvertimeRequestStatus.APPROVED, year, month)
                .stream()
                .map(r -> new OvertimePayrollRow(
                        r.getEmployee().getEmployeeNo(), r.getEmployee().getName(), r.getDate(),
                        r.getStartTime(), r.getEndTime(), r.getHours(), r.getDayType(), r.getTotalPayMultiplier()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LeaveBalanceRow> buildLeaveBalanceRows(UUID actorUserId, LocalDate asOf) {
        List<UUID> employeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(actorUserId, LocalDate.now()))
                .stream().map(Employee::getId).toList();

        return leaveBalanceRepository.findCurrentForEmployees(employeeIds, asOf).stream()
                .map(b -> new LeaveBalanceRow(
                        b.getEmployee().getEmployeeNo(), b.getEmployee().getName(), b.getLeaveType().getName(),
                        b.getPeriodStart(), b.getPeriodEnd(), b.getGrantedDays(), b.getUsedDays(), b.remainingDays()))
                .toList();
    }

    /** Bulk cross-employee export is higher-risk than self-service export (a compromised manager account could exfiltrate many employees' data at once) -- audited via the shared record-audit-event entry point. */
    public void recordReportExport(UUID actorId, String reportName, int rowCount, Map<String, Object> params, HttpServletRequest httpRequest) {
        Map<String, Object> after = new HashMap<>(params);
        after.put("rowCount", rowCount);
        auditService.record(actorId, ActionType.DATA_EXPORT, "User", actorId, null, after, "報表匯出：" + reportName, httpRequest);
    }
}

package com.manpower.reports.service;

import com.manpower.attendance.entity.PunchType;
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
import com.manpower.reports.dto.DailyAttendanceRow;
import com.manpower.reports.dto.LeaveBalanceRow;
import com.manpower.reports.dto.MonthlyAttendanceRow;
import com.manpower.reports.dto.OvertimePayrollRow;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    /** Matches AnomalyEvaluator.LOCAL_ZONE -- "same day" is Asia/Taipei local time everywhere in this app, not UTC. */
    private static final ZoneId LOCAL_ZONE = ZoneId.of("Asia/Taipei");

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

    /**
     * One row per employee per day that has at least one punch in range (absent days
     * aren't synthesized -- that would conflate "no punch" with "on approved leave"
     * without also joining Holiday/LeaveRequest, a different feature). Aggregation
     * happens here in Java, not in SQL, over the raw tuples from
     * {@link PunchRecordRepository#findEffectivePunchesInRange} -- see that query's
     * javadoc for why.
     */
    @Transactional(readOnly = true)
    public List<DailyAttendanceRow> buildDailyAttendanceRows(UUID actorUserId, LocalDate startDate, LocalDate endDate) {
        List<Employee> employees = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(actorUserId, LocalDate.now()));
        Map<UUID, Employee> employeeById = new HashMap<>();
        for (Employee employee : employees) {
            employeeById.put(employee.getId(), employee);
        }
        List<UUID> employeeIds = employees.stream().map(Employee::getId).toList();
        if (employeeIds.isEmpty()) {
            return List.of();
        }

        // Asia/Taipei, not UTC -- "same day" for attendance purposes is defined in
        // local time everywhere else in this app (see AnomalyEvaluator.LOCAL_ZONE /
        // hasCrossLocationPunchToday); a punch between local midnight and 08:00 would
        // otherwise land in the previous UTC day's report.
        OffsetDateTime rangeStart = startDate.atStartOfDay(LOCAL_ZONE).toOffsetDateTime();
        OffsetDateTime rangeEnd = endDate.plusDays(1).atStartOfDay(LOCAL_ZONE).toOffsetDateTime();

        Map<UUID, Map<LocalDate, DayAggregate>> byEmployeeAndDay = new HashMap<>();
        for (Object[] row : punchRecordRepository.findEffectivePunchesInRange(employeeIds, rangeStart, rangeEnd)) {
            UUID employeeId = (UUID) row[0];
            OffsetDateTime effectiveAt = (OffsetDateTime) row[1];
            PunchType punchType = (PunchType) row[2];
            boolean isAnomaly = (Boolean) row[3];

            DayAggregate aggregate = byEmployeeAndDay
                    .computeIfAbsent(employeeId, id -> new HashMap<>())
                    .computeIfAbsent(effectiveAt.atZoneSameInstant(LOCAL_ZONE).toLocalDate(), day -> new DayAggregate());
            aggregate.events.add(new PunchEvent(effectiveAt, punchType));
            if (isAnomaly) {
                aggregate.anomalyCount++;
            }
        }

        List<DailyAttendanceRow> rows = new ArrayList<>();
        for (Map.Entry<UUID, Map<LocalDate, DayAggregate>> employeeEntry : byEmployeeAndDay.entrySet()) {
            Employee employee = employeeById.get(employeeEntry.getKey());
            for (Map.Entry<LocalDate, DayAggregate> dayEntry : employeeEntry.getValue().entrySet()) {
                rows.add(toDailyRow(employee, dayEntry.getKey(), dayEntry.getValue()));
            }
        }
        rows.sort(Comparator.comparing(DailyAttendanceRow::date).thenComparing(DailyAttendanceRow::employeeNo));
        return rows;
    }

    /**
     * Pairs each CLOCK_IN with the next CLOCK_OUT that follows it (in effective-time
     * order) and sums only those matched sessions -- a day with a lunch break (in 09:00,
     * out 12:00, in 13:00, out 18:00) must report 8 worked hours, not the 9-hour span
     * between the day's first clock-in and last clock-out. clockInTime/clockOutTime
     * still show the day's first CLOCK_IN / last CLOCK_OUT for display, independent of
     * how many sessions were actually completed. Does not attempt to reconcile a shift
     * that crosses local midnight (each calendar day is aggregated independently), so an
     * overnight shift shows as two rows with only one of clockIn/clockOut populated on
     * each side.
     */
    private static DailyAttendanceRow toDailyRow(Employee employee, LocalDate date, DayAggregate aggregate) {
        List<PunchEvent> events = new ArrayList<>(aggregate.events);
        events.sort(Comparator.comparing(PunchEvent::at));

        OffsetDateTime firstClockIn = null;
        OffsetDateTime lastClockOut = null;
        OffsetDateTime openClockIn = null;
        long workedMinutes = 0;
        boolean hasCompletePair = false;
        for (PunchEvent event : events) {
            if (event.type() == PunchType.CLOCK_IN) {
                if (firstClockIn == null) {
                    firstClockIn = event.at();
                }
                if (openClockIn == null) {
                    openClockIn = event.at();
                }
            } else if (event.type() == PunchType.CLOCK_OUT) {
                lastClockOut = event.at();
                if (openClockIn != null && event.at().isAfter(openClockIn)) {
                    workedMinutes += Duration.between(openClockIn, event.at()).toMinutes();
                    hasCompletePair = true;
                    openClockIn = null;
                }
            }
        }
        BigDecimal workedHours = hasCompletePair
                ? BigDecimal.valueOf(workedMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)
                : null;
        return new DailyAttendanceRow(
                employee.getId(), employee.getEmployeeNo(), employee.getName(), employee.getDepartment().getName(),
                date, firstClockIn, lastClockOut, workedHours, aggregate.anomalyCount);
    }

    private record PunchEvent(OffsetDateTime at, PunchType type) {
    }

    private static final class DayAggregate {
        private final List<PunchEvent> events = new ArrayList<>();
        private int anomalyCount;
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

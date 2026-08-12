package com.manpower.accounts.web;

import com.manpower.accounts.dto.PersonalDataExportResponse;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.attendance.service.PunchCorrectionRequestService;
import com.manpower.attendance.service.PunchService;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.dto.LeaveRequestResponse;
import com.manpower.leave.dto.OvertimeRequestResponse;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.OvertimeRequest;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.OvertimeRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

/**
 * 個資法第 3、11 條：當事人得請求查詢、閱覽或複製其個人資料。彙整本人在系統中的
 * 主要個資（員工基本資料、打卡紀錄、補打卡申請、請假／加班申請）成單一 JSON 快照，
 * 對應 Django 版的 my_data_export view -- 這個端點是 B0-B9 後端重寫規劃時遺漏的缺口，
 * 前端 DataPrivacyPanel 的「匯出我的資料」按鈕在此之前一直沒有對應的後端實作。
 */
@RestController
@RequestMapping("/api/my-data")
public class PersonalDataExportController {

    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final PunchRecordRepository punchRecordRepository;
    private final PunchService punchService;
    private final PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    private final PunchCorrectionRequestService punchCorrectionRequestService;
    private final LeaveRequestRepository leaveRequestRepository;
    private final OvertimeRequestRepository overtimeRequestRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public PersonalDataExportController(
            EmployeeRepository employeeRepository,
            EmployeeService employeeService,
            PunchRecordRepository punchRecordRepository,
            PunchService punchService,
            PunchCorrectionRequestRepository punchCorrectionRequestRepository,
            PunchCorrectionRequestService punchCorrectionRequestService,
            LeaveRequestRepository leaveRequestRepository,
            OvertimeRequestRepository overtimeRequestRepository,
            CurrentUserService currentUserService,
            AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.punchRecordRepository = punchRecordRepository;
        this.punchService = punchService;
        this.punchCorrectionRequestRepository = punchCorrectionRequestRepository;
        this.punchCorrectionRequestService = punchCorrectionRequestService;
        this.leaveRequestRepository = leaveRequestRepository;
        this.overtimeRequestRepository = overtimeRequestRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @GetMapping("/export")
    @Transactional
    public PersonalDataExportResponse export(HttpServletRequest httpRequest) {
        var userId = currentUserService.requireCurrentUserId();
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));

        List<com.manpower.attendance.dto.PunchResponse> punchRecords = punchRecordRepository
                .findAll((root, query, cb) -> cb.equal(root.get("employee").get("id"), employee.getId()))
                .stream().map(punchService::toResponse).toList();

        List<com.manpower.attendance.dto.PunchCorrectionResponse> punchCorrectionRequests = punchCorrectionRequestRepository
                .findAll((root, query, cb) -> cb.equal(root.get("employee").get("id"), employee.getId()))
                .stream().map(punchCorrectionRequestService::toResponse).toList();

        List<LeaveRequestResponse> leaveRequests = leaveRequestRepository
                .findAll((root, query, cb) -> cb.equal(root.get("employee").get("id"), employee.getId()))
                .stream().map(PersonalDataExportController::toLeaveResponse).toList();

        List<OvertimeRequestResponse> overtimeRequests = overtimeRequestRepository
                .findAll((root, query, cb) -> cb.equal(root.get("employee").get("id"), employee.getId()))
                .stream().map(PersonalDataExportController::toOvertimeResponse).toList();

        // 自助匯出風險較低，但仍留下軌跡供事後追查是否異常（對應 Django 版落差分析 F-1）。
        auditService.record(
                userId,
                ActionType.DATA_EXPORT,
                "Employee",
                employee.getId(),
                null,
                Map.of(
                        "punchRecords", punchRecords.size(),
                        "punchCorrectionRequests", punchCorrectionRequests.size(),
                        "leaveRequests", leaveRequests.size(),
                        "overtimeRequests", overtimeRequests.size()),
                "當事人自助匯出個人資料",
                httpRequest);

        return new PersonalDataExportResponse(
                OffsetDateTime.now(),
                employeeService.toResponse(employee),
                punchRecords,
                punchCorrectionRequests,
                leaveRequests,
                overtimeRequests);
    }

    private static LeaveRequestResponse toLeaveResponse(LeaveRequest r) {
        return new LeaveRequestResponse(
                r.getId(), r.getEmployee().getId(), r.getLeaveType().getId(), r.getStartDate(), r.getEndDate(),
                r.getDays(), r.getReason(), r.getStatus());
    }

    private static OvertimeRequestResponse toOvertimeResponse(OvertimeRequest r) {
        return new OvertimeRequestResponse(
                r.getId(), r.getEmployee().getId(), r.getDate(), r.getStartTime(), r.getEndTime(),
                r.getHours(), r.getDayType(), r.getPayMultiplierBreakdown(), r.getTotalPayMultiplier(),
                r.getReason(), r.getStatus());
    }
}

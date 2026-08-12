package com.manpower.attendance.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.attendance.dto.PunchRequest;
import com.manpower.attendance.dto.PunchResponse;
import com.manpower.attendance.service.PunchService;
import com.manpower.employees.repository.EmployeeRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PunchController {

    private final PunchService punchService;
    private final EmployeeRepository employeeRepository;
    private final CurrentUserService currentUserService;

    public PunchController(PunchService punchService, EmployeeRepository employeeRepository, CurrentUserService currentUserService) {
        this.punchService = punchService;
        this.employeeRepository = employeeRepository;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/api/punch")
    @ResponseStatus(HttpStatus.CREATED)
    public PunchResponse punch(@Valid @RequestBody PunchRequest request, HttpServletRequest httpRequest) {
        var userId = currentUserService.requireCurrentUserId();
        var employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new NoLinkedEmployeeException());
        var record = punchService.submitPunch(employee, userId, request, httpRequest);
        return punchService.toResponse(record);
    }

    @ExceptionHandler(NoLinkedEmployeeException.class)
    public ProblemDetail handleNoLinkedEmployee(NoLinkedEmployeeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "此帳號未關聯員工主檔，無法打卡。");
    }

    @ExceptionHandler(com.manpower.attendance.service.MockLocationDetectedException.class)
    public ProblemDetail handleMockLocation(com.manpower.attendance.service.MockLocationDetectedException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    private static class NoLinkedEmployeeException extends RuntimeException {
    }
}

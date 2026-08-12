package com.manpower.leave.web;

import com.manpower.leave.dto.LeaveTypeResponse;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveTypeRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reference data, open to all authenticated users. */
@RestController
@RequestMapping("/api/leave-types")
public class LeaveTypeController {

    private final LeaveTypeRepository leaveTypeRepository;

    public LeaveTypeController(LeaveTypeRepository leaveTypeRepository) {
        this.leaveTypeRepository = leaveTypeRepository;
    }

    @GetMapping
    public List<LeaveTypeResponse> list() {
        return leaveTypeRepository.findAll().stream().map(LeaveTypeController::toResponse).toList();
    }

    private static LeaveTypeResponse toResponse(LeaveType leaveType) {
        return new LeaveTypeResponse(
                leaveType.getId(), leaveType.getCode(), leaveType.getName(), leaveType.isPaid(),
                leaveType.isRequiresApproval(), leaveType.isActive());
    }
}

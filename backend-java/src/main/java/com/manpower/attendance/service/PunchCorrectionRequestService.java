package com.manpower.attendance.service;

import com.manpower.approvals.service.ApprovalService;
import com.manpower.attendance.dto.PunchCorrectionCreateRequest;
import com.manpower.attendance.dto.PunchCorrectionResponse;
import com.manpower.attendance.entity.CorrectionAction;
import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.locations.entity.Location;
import com.manpower.locations.repository.LocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service creation, wrapping the save + approval-flow start in one transaction --
 * mirrors the Django project's SelfServiceRequestMixin (serializer.save() +
 * start_approval_flow() together).
 */
@Service
public class PunchCorrectionRequestService {

    private final PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    private final PunchRecordRepository punchRecordRepository;
    private final LocationRepository locationRepository;
    private final ApprovalService approvalService;

    public PunchCorrectionRequestService(
            PunchCorrectionRequestRepository punchCorrectionRequestRepository,
            PunchRecordRepository punchRecordRepository,
            LocationRepository locationRepository,
            ApprovalService approvalService) {
        this.punchCorrectionRequestRepository = punchCorrectionRequestRepository;
        this.punchRecordRepository = punchRecordRepository;
        this.locationRepository = locationRepository;
        this.approvalService = approvalService;
    }

    @Transactional
    public PunchCorrectionRequest create(Employee employee, com.manpower.accounts.entity.User requester, PunchCorrectionCreateRequest request) {
        PunchCorrectionRequest correction;
        if (request.action() == CorrectionAction.ADD) {
            if (request.locationId() == null || request.punchType() == null) {
                throw new DomainValidationException("新增缺漏打卡需要指定地點與打卡類型。");
            }
            Location location = locationRepository.findById(request.locationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + request.locationId()));
            correction = PunchCorrectionRequest.add(employee, location, request.punchType(), request.correctedTimestamp(), request.reason());
        } else {
            if (request.targetPunchRecordId() == null) {
                throw new DomainValidationException("修正既有打卡時間需要指定欲修正的打卡紀錄。");
            }
            var target = punchRecordRepository.findById(request.targetPunchRecordId())
                    .orElseThrow(() -> new ResourceNotFoundException("Punch record not found: " + request.targetPunchRecordId()));
            correction = PunchCorrectionRequest.modify(employee, target, request.correctedTimestamp(), request.reason());
        }

        correction = punchCorrectionRequestRepository.save(correction);
        approvalService.startApprovalFlow(requester, ApprovalTargetType.PUNCH_CORRECTION_REQUEST, correction.getId(), correction);
        return correction;
    }

    public PunchCorrectionResponse toResponse(PunchCorrectionRequest correction) {
        return new PunchCorrectionResponse(
                correction.getId(),
                correction.getEmployee().getId(),
                correction.getAction(),
                correction.getTargetPunchRecord() == null ? null : correction.getTargetPunchRecord().getId(),
                correction.getLocation().getId(),
                correction.getPunchType(),
                correction.getCorrectedTimestamp(),
                correction.getReason(),
                correction.getStatus());
    }
}

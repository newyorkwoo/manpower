package com.manpower.compliance.service;

import com.manpower.accounts.entity.User;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.compliance.dto.DataSubjectRequestCreateRequest;
import com.manpower.compliance.dto.DataSubjectRequestResolveRequest;
import com.manpower.compliance.dto.DataSubjectRequestResponse;
import com.manpower.compliance.entity.DataSubjectRequest;
import com.manpower.compliance.repository.DataSubjectRequestRepository;
import com.manpower.employees.entity.Employee;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolution is a deliberate addition beyond the Django project's scope: there,
 * resolving a request only happened via Django Admin (noted as intentional in that
 * code); this stack has no Django-Admin equivalent, so an admin-gated resolve endpoint
 * closes that gap (backs Phase F7's admin section) rather than silently dropping it.
 */
@Service
public class DataSubjectRequestService {

    private final DataSubjectRequestRepository dataSubjectRequestRepository;
    private final AuditService auditService;

    public DataSubjectRequestService(DataSubjectRequestRepository dataSubjectRequestRepository, AuditService auditService) {
        this.dataSubjectRequestRepository = dataSubjectRequestRepository;
        this.auditService = auditService;
    }

    @Transactional
    public DataSubjectRequest create(Employee employee, DataSubjectRequestCreateRequest request) {
        return dataSubjectRequestRepository.save(
                new DataSubjectRequest(employee, request.requestType(), request.detail()));
    }

    @Transactional
    public DataSubjectRequest resolve(UUID id, DataSubjectRequestResolveRequest request, User actor, HttpServletRequest httpRequest) {
        DataSubjectRequest dsr = dataSubjectRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Data subject request not found: " + id));
        var before = Map.<String, Object>of("status", dsr.getStatus().name());

        dsr.setStatus(request.status());
        dsr.setResolutionNote(request.resolutionNote() == null ? "" : request.resolutionNote());
        dsr.setResolvedBy(actor);
        dsr.setResolvedAt(OffsetDateTime.now());
        dsr = dataSubjectRequestRepository.save(dsr);

        auditService.record(
                actor.getId(), ActionType.DATA_SUBJECT_REQUEST_RESOLVED, "DataSubjectRequest", dsr.getId(),
                before, Map.of("status", dsr.getStatus().name()), dsr.getResolutionNote(), httpRequest);

        return dsr;
    }

    public DataSubjectRequestResponse toResponse(DataSubjectRequest dsr) {
        return new DataSubjectRequestResponse(
                dsr.getId(), dsr.getEmployee().getId(), dsr.getRequestType(), dsr.getDetail(),
                dsr.getStatus(), dsr.getCreatedAt(), dsr.getResolvedAt(), dsr.getResolutionNote());
    }
}

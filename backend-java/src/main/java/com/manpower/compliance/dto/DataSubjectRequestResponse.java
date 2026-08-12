package com.manpower.compliance.dto;

import com.manpower.compliance.entity.DataSubjectRequestStatus;
import com.manpower.compliance.entity.DataSubjectRequestType;
import java.time.OffsetDateTime;
import java.util.UUID;

public record DataSubjectRequestResponse(
        UUID id,
        UUID employeeId,
        DataSubjectRequestType requestType,
        String detail,
        DataSubjectRequestStatus status,
        OffsetDateTime resolvedAt,
        String resolutionNote) {
}

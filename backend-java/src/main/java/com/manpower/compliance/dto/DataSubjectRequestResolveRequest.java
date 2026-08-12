package com.manpower.compliance.dto;

import com.manpower.compliance.entity.DataSubjectRequestStatus;
import jakarta.validation.constraints.NotNull;

public record DataSubjectRequestResolveRequest(@NotNull DataSubjectRequestStatus status, String resolutionNote) {
}

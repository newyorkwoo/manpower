package com.manpower.compliance.dto;

import com.manpower.compliance.entity.DataSubjectRequestType;
import jakarta.validation.constraints.NotNull;

public record DataSubjectRequestCreateRequest(@NotNull DataSubjectRequestType requestType, String detail) {
}

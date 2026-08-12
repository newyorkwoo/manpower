package com.manpower.attendance.dto;

import com.manpower.attendance.entity.CorrectionAction;
import com.manpower.attendance.entity.PunchType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PunchCorrectionCreateRequest(
        @NotNull CorrectionAction action,
        UUID targetPunchRecordId,
        UUID locationId,
        PunchType punchType,
        @NotNull OffsetDateTime correctedTimestamp,
        @NotBlank String reason) {
}

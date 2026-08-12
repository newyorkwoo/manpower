package com.manpower.attendance.dto;

import com.manpower.attendance.entity.CorrectionAction;
import com.manpower.attendance.entity.PunchCorrectionRequestStatus;
import com.manpower.attendance.entity.PunchType;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PunchCorrectionResponse(
        UUID id,
        UUID employeeId,
        CorrectionAction action,
        UUID targetPunchRecordId,
        UUID locationId,
        PunchType punchType,
        OffsetDateTime correctedTimestamp,
        String reason,
        PunchCorrectionRequestStatus status) {
}

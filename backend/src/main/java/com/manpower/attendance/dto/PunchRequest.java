package com.manpower.attendance.dto;

import com.manpower.attendance.entity.PunchType;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.locationtech.jts.geom.Point;

public record PunchRequest(
        @NotNull UUID locationId,
        @NotNull PunchType punchType,
        @NotNull Point point,
        Double accuracyMeters,
        @NotNull String deviceId,
        OffsetDateTime deviceTimestamp,
        boolean mockLocation) {
}

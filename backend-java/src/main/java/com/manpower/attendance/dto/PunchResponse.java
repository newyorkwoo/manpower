package com.manpower.attendance.dto;

import com.manpower.attendance.entity.PunchSource;
import com.manpower.attendance.entity.PunchType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.locationtech.jts.geom.Point;

public record PunchResponse(
        UUID id,
        UUID employeeId,
        UUID locationId,
        PunchType punchType,
        OffsetDateTime timestamp,
        OffsetDateTime effectiveTimestamp,
        PunchSource source,
        Point point,
        Double gpsAccuracyMeters,
        String deviceId,
        boolean withinFence,
        boolean authorizedLocation,
        List<String> anomalyReasons,
        boolean anomaly,
        boolean reviewed,
        OffsetDateTime reviewedAt,
        String reviewNote) {
}

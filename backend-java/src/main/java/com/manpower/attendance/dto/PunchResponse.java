package com.manpower.attendance.dto;

import com.manpower.attendance.entity.PunchSource;
import com.manpower.attendance.entity.PunchType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.locationtech.jts.geom.Point;

/**
 * employeeName/locationName/reviewedByEmployeeNo are denormalized display fields, not just
 * raw foreign key ids -- the manager-facing anomaly review screen needs to show who/where
 * without the frontend doing its own N+1 employee/location lookups per row.
 */
public record PunchResponse(
        UUID id,
        UUID employeeId,
        String employeeName,
        UUID locationId,
        String locationName,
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
        String reviewedByEmployeeNo,
        String reviewNote) {
}

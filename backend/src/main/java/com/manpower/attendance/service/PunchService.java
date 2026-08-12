package com.manpower.attendance.service;

import com.manpower.attendance.dto.PunchRequest;
import com.manpower.attendance.dto.PunchResponse;
import com.manpower.attendance.entity.AnomalyReason;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.locations.entity.Location;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.locations.service.GeofencingService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The punch write path -- this is what the whole rewrite's high-concurrency design
 * targets (100+ employees punching in the same shift-change window). Per punch, this
 * touches: one cached authorization check (GeofencingService, 20s TTL Caffeine cache),
 * one native fence-geometry query, one device-binding lookup (occasionally an
 * advisory-lock-protected bind), one explicit-range cross-location check hitting the
 * (employee, timestamp) index directly, and the final insert -- all within a single
 * narrow transaction (nothing here does unrelated slow work inside it).
 *
 * One correction from the original plan: the plan called for moving an audit-log write
 * to after commit via an async listener to shave latency off the hot path. Re-reading
 * the Django project's actual services.py (not just the earlier inventory summary of
 * it) shows that's based on a wrong premise -- submit_punch only ever writes an
 * AuditLog on the MOCK_LOCATION_DETECTED path, which REJECTS the request and creates no
 * PunchRecord. There is no dual PunchRecord+AuditLog write on the successful path to
 * begin with, so there's nothing to make async there; this port doesn't add complexity
 * that the actual behavior doesn't call for.
 */
@Service
public class PunchService {

    private static final double LOW_GPS_ACCURACY_THRESHOLD_METERS = 100;

    private final PunchRecordRepository punchRecordRepository;
    private final LocationRepository locationRepository;
    private final GeofencingService geofencingService;
    private final DeviceBindingService deviceBindingService;
    private final AnomalyEvaluator anomalyEvaluator;
    private final AuditService auditService;

    public PunchService(
            PunchRecordRepository punchRecordRepository,
            LocationRepository locationRepository,
            GeofencingService geofencingService,
            DeviceBindingService deviceBindingService,
            AnomalyEvaluator anomalyEvaluator,
            AuditService auditService) {
        this.punchRecordRepository = punchRecordRepository;
        this.locationRepository = locationRepository;
        this.geofencingService = geofencingService;
        this.deviceBindingService = deviceBindingService;
        this.anomalyEvaluator = anomalyEvaluator;
        this.auditService = auditService;
    }

    @Transactional
    public PunchRecord submitPunch(Employee employee, UUID actorUserId, PunchRequest request, HttpServletRequest httpRequest) {
        Location location = locationRepository.findById(request.locationId())
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + request.locationId()));

        if (request.mockLocation()) {
            auditService.record(
                    actorUserId,
                    ActionType.MOCK_LOCATION_DETECTED,
                    "Employee",
                    employee.getId(),
                    null,
                    Map.of("deviceId", request.deviceId(), "locationId", location.getId().toString()),
                    "偵測到模擬定位，打卡請求已拒絕。",
                    httpRequest);
            throw new MockLocationDetectedException();
        }

        OffsetDateTime now = OffsetDateTime.now();
        List<String> anomalyReasons = new ArrayList<>();

        var eligibility = geofencingService.checkPunchEligibility(employee.getId(), location, request.point(), LocalDate.now());
        if (!eligibility.isAuthorizedLocation()) {
            anomalyReasons.add(AnomalyReason.UNAUTHORIZED_LOCATION.name());
        }
        if (!eligibility.isWithinFence()) {
            anomalyReasons.add(AnomalyReason.OUT_OF_FENCE.name());
        }
        if (request.accuracyMeters() != null && request.accuracyMeters() > LOW_GPS_ACCURACY_THRESHOLD_METERS) {
            anomalyReasons.add(AnomalyReason.LOW_GPS_ACCURACY.name());
        }
        if (!deviceBindingService.resolveDeviceBinding(employee, request.deviceId())) {
            anomalyReasons.add(AnomalyReason.UNRECOGNIZED_DEVICE.name());
        }
        if (anomalyEvaluator.hasClockDrift(request.deviceTimestamp(), now)) {
            anomalyReasons.add(AnomalyReason.CLOCK_DRIFT.name());
        }
        if (anomalyEvaluator.hasCrossLocationPunchToday(employee.getId(), location.getId(), now)) {
            anomalyReasons.add(AnomalyReason.CROSS_LOCATION.name());
        }

        PunchRecord record = new PunchRecord(employee, location, request.punchType(), request.point());
        record.setGpsAccuracyMeters(request.accuracyMeters());
        record.setDeviceId(request.deviceId());
        record.setDeviceTimestamp(request.deviceTimestamp());
        record.setWithinFence(eligibility.isWithinFence());
        record.setAuthorizedLocation(eligibility.isAuthorizedLocation());
        record.setAnomalyReasons(anomalyReasons);
        record.setAnomaly(!anomalyReasons.isEmpty());
        return punchRecordRepository.save(record);
    }

    public PunchResponse toResponse(PunchRecord record) {
        return new PunchResponse(
                record.getId(),
                record.getEmployee().getId(),
                record.getEmployee().getName(),
                record.getLocation().getId(),
                record.getLocation().getName(),
                record.getPunchType(),
                record.getTimestamp(),
                record.getEffectiveTimestamp(),
                record.getSource(),
                record.getPoint(),
                record.getGpsAccuracyMeters(),
                record.getDeviceId(),
                record.isWithinFence(),
                record.isAuthorizedLocation(),
                record.getAnomalyReasons(),
                record.isAnomaly(),
                record.isReviewed(),
                record.getReviewedAt(),
                record.getReviewedBy() == null ? null : record.getReviewedBy().getEmployeeNo(),
                record.getReviewNote());
    }
}

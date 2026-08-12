package com.manpower.attendance.service;

import com.manpower.attendance.repository.PunchRecordRepository;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AnomalyEvaluator {

    private static final ZoneId LOCAL_ZONE = ZoneId.of("Asia/Taipei");
    private static final long CLOCK_DRIFT_THRESHOLD_SECONDS = 300;

    private final PunchRecordRepository punchRecordRepository;

    public AnomalyEvaluator(PunchRecordRepository punchRecordRepository) {
        this.punchRecordRepository = punchRecordRepository;
    }

    public boolean hasCrossLocationPunchToday(UUID employeeId, UUID locationId, OffsetDateTime asOf) {
        var localDate = asOf.atZoneSameInstant(LOCAL_ZONE).toLocalDate();
        OffsetDateTime dayStart = localDate.atStartOfDay(LOCAL_ZONE).toOffsetDateTime();
        OffsetDateTime dayEnd = localDate.plusDays(1).atStartOfDay(LOCAL_ZONE).toOffsetDateTime();
        return punchRecordRepository.existsCrossLocationPunchToday(employeeId, locationId, dayStart, dayEnd);
    }

    public boolean hasClockDrift(OffsetDateTime deviceTimestamp, OffsetDateTime asOf) {
        if (deviceTimestamp == null) {
            return false;
        }
        return Math.abs(java.time.Duration.between(deviceTimestamp, asOf).getSeconds()) > CLOCK_DRIFT_THRESHOLD_SECONDS;
    }
}

package com.manpower.attendance.repository;

import com.manpower.attendance.entity.PunchRecord;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PunchRecordRepository extends JpaRepository<PunchRecord, UUID>, JpaSpecificationExecutor<PunchRecord> {

    /**
     * Explicit half-open range on "timestamp", not a date-truncating function --
     * hits the (employee, timestamp) composite index directly. The Django project's
     * equivalent used {@code timestamp__date = as_of.date()}, which applies a
     * timezone-conversion function to the column and can't be answered as a pure
     * index range scan.
     */
    @Query("""
            SELECT COUNT(p) > 0 FROM PunchRecord p
            WHERE p.employee.id = :employeeId
              AND p.location.id <> :locationId
              AND p.timestamp >= :dayStart AND p.timestamp < :dayEnd
            """)
    boolean existsCrossLocationPunchToday(
            @Param("employeeId") UUID employeeId,
            @Param("locationId") UUID locationId,
            @Param("dayStart") OffsetDateTime dayStart,
            @Param("dayEnd") OffsetDateTime dayEnd);
}

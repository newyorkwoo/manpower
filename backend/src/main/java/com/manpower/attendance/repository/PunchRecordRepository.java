package com.manpower.attendance.repository;

import com.manpower.attendance.entity.PunchRecord;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * Per-employee monthly work-day count (distinct CLOCK_IN days) and anomaly count,
     * keyed on effective_at (COALESCE(effective_timestamp, timestamp)) -- the single
     * canonical "time this punch actually represents" definition (see
     * PunchRecord.effectiveAt()), not the server-write timestamp.
     */
    @Query(
            value = """
                    SELECT employee_id AS employeeId,
                           COUNT(DISTINCT CASE WHEN punch_type = 'CLOCK_IN'
                                THEN (COALESCE(effective_timestamp, "timestamp"))::date END) AS workDays,
                           COUNT(*) FILTER (WHERE is_anomaly) AS anomalyCount
                    FROM attendance_punchrecord
                    WHERE employee_id IN (:employeeIds)
                      AND EXTRACT(YEAR FROM COALESCE(effective_timestamp, "timestamp")) = :year
                      AND EXTRACT(MONTH FROM COALESCE(effective_timestamp, "timestamp")) = :month
                    GROUP BY employee_id
                    """,
            nativeQuery = true)
    List<Object[]> monthlyPunchStats(@Param("employeeIds") List<UUID> employeeIds, @Param("year") int year, @Param("month") int month);

    /**
     * Raw (employeeId, effective-at, punchType, isAnomaly) tuples for a date range --
     * deliberately NOT grouped by day in SQL (unlike monthlyPunchStats): JPQL, not
     * native SQL, so effective_at stays the entity's own OffsetDateTime mapping
     * instead of guessing how the driver surfaces a native timestamptz aggregate.
     * ReportService groups these into per-employee-per-day rows in Java, the same way
     * monthlyLeaveDays already does non-trivial aggregation Java-side.
     */
    @Query("""
            SELECT p.employee.id,
                   CASE WHEN p.effectiveTimestamp IS NOT NULL THEN p.effectiveTimestamp ELSE p.timestamp END,
                   p.punchType,
                   p.anomaly
            FROM PunchRecord p
            WHERE p.employee.id IN :employeeIds
              AND (CASE WHEN p.effectiveTimestamp IS NOT NULL THEN p.effectiveTimestamp ELSE p.timestamp END) >= :rangeStart
              AND (CASE WHEN p.effectiveTimestamp IS NOT NULL THEN p.effectiveTimestamp ELSE p.timestamp END) < :rangeEnd
            """)
    List<Object[]> findEffectivePunchesInRange(
            @Param("employeeIds") List<UUID> employeeIds,
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);

    long countByTimestampBefore(OffsetDateTime cutoff);

    /**
     * A punch still referenced by a PunchCorrectionRequest.targetPunchRecord (default
     * Postgres FK behavior, no ON DELETE clause -- matches the Django project's
     * on_delete=PROTECT) makes this whole bulk DELETE fail atomically, same as
     * Django's collector-based delete raising ProtectedError before touching any row.
     * See RetentionPurgeService for how the caller handles that.
     */
    @Modifying
    @Query("DELETE FROM PunchRecord p WHERE p.timestamp < :cutoff")
    long deleteByTimestampBefore(@Param("cutoff") OffsetDateTime cutoff);
}

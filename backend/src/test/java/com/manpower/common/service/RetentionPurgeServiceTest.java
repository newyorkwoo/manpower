package com.manpower.common.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.entity.PunchType;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.locations.entity.Location;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Deliberately NOT @Transactional at the class level: RetentionPurgeService's punch
 * deletion runs in its own REQUIRES_NEW transaction (see PunchRecordPurgeStep), which
 * can only see COMMITTED data from other transactions under normal READ COMMITTED
 * isolation. Wrapping this test in one long-lived rollback-only transaction would mean
 * the correction request created here is never actually committed, so the FK
 * constraint this test exists to exercise would never trigger. Each repository call
 * commits on its own instead, matching how the real application actually runs.
 */
class RetentionPurgeServiceTest extends AbstractIntegrationTest {

    @Autowired
    private RetentionPurgeService retentionPurgeService;
    @Autowired
    private PunchRecordRepository punchRecordRepository;
    @Autowired
    private PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private DataSource dataSource;

    @Test
    void dryRunReportsEligibleCountsWithoutDeletingAnything() {
        Employee employee = employee();
        Location location = location(employee);
        PunchRecord oldRecord = savePunchRecordWithTimestamp(employee, location, OffsetDateTime.now().minusYears(6));

        var result = retentionPurgeService.purgeExpiredRecords(false);

        assertThat(result.eligiblePunchCount()).isGreaterThanOrEqualTo(1);
        assertThat(result.deletedPunchCount()).isEqualTo(0);
        assertThat(punchRecordRepository.findById(oldRecord.getId())).isPresent();
    }

    @Test
    void confirmDeletesRecordsPastTheRetentionCutoff() {
        Employee employee = employee();
        Location location = location(employee);
        PunchRecord oldRecord = savePunchRecordWithTimestamp(employee, location, OffsetDateTime.now().minusYears(6));
        PunchRecord recentRecord = savePunchRecordWithTimestamp(employee, location, OffsetDateTime.now().minusDays(1));

        var result = retentionPurgeService.purgeExpiredRecords(true);
        assertThat(result.deletedPunchCount()).isGreaterThanOrEqualTo(1);

        assertThat(punchRecordRepository.findById(oldRecord.getId())).isEmpty();
        assertThat(punchRecordRepository.findById(recentRecord.getId())).isPresent();
    }

    @Test
    void aPunchRecordStillReferencedByACorrectionRequestIsNotDeleted() {
        Employee employee = employee();
        Location location = location(employee);
        PunchRecord oldRecord = savePunchRecordWithTimestamp(employee, location, OffsetDateTime.now().minusYears(6));
        var correction = punchCorrectionRequestRepository.save(PunchCorrectionRequest.modify(
                employee, oldRecord, OffsetDateTime.now().minusYears(6).plusHours(1), "correction referencing an old punch"));

        try {
            var result = retentionPurgeService.purgeExpiredRecords(true);

            assertThat(punchRecordRepository.findById(oldRecord.getId())).isPresent();
            assertThat(result.deletedPunchCount()).isEqualTo(0);
            assertThat(result.protectedPunchCount()).isGreaterThanOrEqualTo(1);
        } finally {
            // This test's whole point is a punch record the retention purge can NEVER
            // delete while the reference exists. Each repository call here commits on
            // its own (no @Transactional on this test class -- see the class javadoc),
            // so without this cleanup the row would permanently block every other
            // test's bulk DELETE for the rest of the suite run, since one bulk
            // statement covering ALL eligible rows fails atomically if ANY of them
            // is still referenced.
            punchCorrectionRequestRepository.delete(correction);
            punchRecordRepository.delete(oldRecord);
        }
    }

    private PunchRecord savePunchRecordWithTimestamp(Employee employee, Location location, OffsetDateTime timestamp) {
        PunchRecord record = new PunchRecord(employee, location, PunchType.CLOCK_IN, GeoPoints.of(121.5, 25.0));
        record.setDeviceId("RETENTION-TEST-DEVICE");
        record.setWithinFence(true);
        record.setAuthorizedLocation(true);
        record = punchRecordRepository.save(record);
        // timestamp has a field-initializer default (now()); overwrite directly since
        // there's no setter path for it in normal application code (server-authoritative).
        new JdbcTemplate(dataSource).update(
                "UPDATE attendance_punchrecord SET \"timestamp\" = ? WHERE id = ?", timestamp, record.getId());
        return punchRecordRepository.findById(record.getId()).orElseThrow();
    }

    private Employee employee() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("PURGE-LE-" + System.nanoTime() % 100000, "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "PURGE-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "PURGE-E-" + System.nanoTime() % 100000, "Purge Test Employee",
                "A" + (100000000 + (System.nanoTime() % 900000000)), le.getId(), dept.getId(), null, null, LocalDate.of(2015, 1, 1)));
    }

    private Location location(Employee employee) {
        return locationRepository.save(Location.circleFence(
                employee.getLegalEntity(), "PURGE-LOC-" + System.nanoTime() % 100000, "Site", GeoPoints.of(121.5, 25.0), 100));
    }
}

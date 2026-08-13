package com.manpower.locations.repository;

import com.manpower.locations.entity.EmployeeLocationPermission;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeLocationPermissionRepository extends JpaRepository<EmployeeLocationPermission, UUID> {

    /** Narrow, single-location query -- the punch hot path only ever needs one location's answer, not the employee's whole permission set. */
    @Query("""
            SELECT p FROM EmployeeLocationPermission p
            WHERE p.employee.id = :employeeId AND p.location.id = :locationId
              AND p.effectiveFrom <= :asOf AND (p.effectiveTo IS NULL OR p.effectiveTo >= :asOf)
            """)
    List<EmployeeLocationPermission> findActiveForEmployeeAndLocation(
            @Param("employeeId") UUID employeeId, @Param("locationId") UUID locationId, @Param("asOf") LocalDate asOf);

    /** Broader query for the self-service "which locations can I punch at" list (low-frequency, populating a dropdown -- not on the punch write path). */
    @Query("""
            SELECT p FROM EmployeeLocationPermission p
            WHERE p.employee.id = :employeeId
              AND p.effectiveFrom <= :asOf AND (p.effectiveTo IS NULL OR p.effectiveTo >= :asOf)
            """)
    List<EmployeeLocationPermission> findActiveForEmployee(@Param("employeeId") UUID employeeId, @Param("asOf") LocalDate asOf);

    /** Admin-facing "who currently has access to this location" view -- includes full grant/revoke history, not just the currently-active rows. */
    List<EmployeeLocationPermission> findByLocationIdOrderByGrantedAtDesc(UUID locationId);

    /** Rows fanned out from a given group grant -- used by LocationGroupPermissionService.resync (diff against current department/job-group membership) and .revoke (expire only these). */
    List<EmployeeLocationPermission> findBySourceGroupPermissionId(UUID sourceGroupPermissionId);
}

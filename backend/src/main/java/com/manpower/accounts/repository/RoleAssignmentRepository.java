package com.manpower.accounts.repository;

import com.manpower.accounts.entity.RoleAssignment;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {

    @Query("""
            SELECT ra FROM RoleAssignment ra
            WHERE ra.user.id = :userId
              AND ra.effectiveFrom <= :asOf
              AND (ra.effectiveTo IS NULL OR ra.effectiveTo >= :asOf)
            """)
    List<RoleAssignment> findActiveForUser(@Param("userId") UUID userId, @Param("asOf") LocalDate asOf);
}

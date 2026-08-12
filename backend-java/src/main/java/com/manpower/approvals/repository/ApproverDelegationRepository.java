package com.manpower.approvals.repository;

import com.manpower.approvals.entity.ApproverDelegation;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApproverDelegationRepository extends JpaRepository<ApproverDelegation, UUID> {

    @Query("""
            SELECT d FROM ApproverDelegation d
            WHERE d.delegator.id = :delegatorId
              AND d.effectiveFrom <= :asOf AND (d.effectiveTo IS NULL OR d.effectiveTo >= :asOf)
            """)
    List<ApproverDelegation> findActiveForDelegator(@Param("delegatorId") UUID delegatorId, @Param("asOf") LocalDate asOf);
}

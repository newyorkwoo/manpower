package com.manpower.approvals.repository;

import com.manpower.approvals.entity.ApprovalStep;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApprovalStepRepository extends JpaRepository<ApprovalStep, UUID> {

    @Query("""
            SELECT s FROM ApprovalStep s
            WHERE s.approver.id = :userId OR s.delegatedFrom.id = :userId
            ORDER BY s.createdAt DESC
            """)
    java.util.List<ApprovalStep> findForApproverOrDelegate(@Param("userId") UUID userId);
}

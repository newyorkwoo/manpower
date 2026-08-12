package com.manpower.approvals.repository;

import com.manpower.approvals.entity.ApprovalFlow;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalFlowRepository extends JpaRepository<ApprovalFlow, UUID> {
}

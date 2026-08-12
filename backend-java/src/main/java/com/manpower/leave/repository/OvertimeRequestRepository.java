package com.manpower.leave.repository;

import com.manpower.leave.entity.OvertimeRequest;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface OvertimeRequestRepository extends JpaRepository<OvertimeRequest, UUID>, JpaSpecificationExecutor<OvertimeRequest> {
}

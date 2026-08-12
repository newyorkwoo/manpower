package com.manpower.attendance.repository;

import com.manpower.attendance.entity.PunchCorrectionRequest;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PunchCorrectionRequestRepository
        extends JpaRepository<PunchCorrectionRequest, UUID>, JpaSpecificationExecutor<PunchCorrectionRequest> {
}

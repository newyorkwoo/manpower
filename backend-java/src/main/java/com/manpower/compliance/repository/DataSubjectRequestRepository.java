package com.manpower.compliance.repository;

import com.manpower.compliance.entity.DataSubjectRequest;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface DataSubjectRequestRepository
        extends JpaRepository<DataSubjectRequest, UUID>, JpaSpecificationExecutor<DataSubjectRequest> {
}

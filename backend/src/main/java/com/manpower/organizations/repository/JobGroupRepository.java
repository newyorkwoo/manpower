package com.manpower.organizations.repository;

import com.manpower.organizations.entity.JobGroup;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobGroupRepository extends JpaRepository<JobGroup, UUID> {
}

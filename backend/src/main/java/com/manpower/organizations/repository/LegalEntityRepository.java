package com.manpower.organizations.repository;

import com.manpower.organizations.entity.LegalEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LegalEntityRepository extends JpaRepository<LegalEntity, UUID> {
}

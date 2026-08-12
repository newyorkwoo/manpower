package com.manpower.compliance.repository;

import com.manpower.compliance.entity.Holiday;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

    List<Holiday> findByLegalEntityIdAndActiveTrueAndDateBetween(UUID legalEntityId, LocalDate start, LocalDate end);
}

package com.manpower.compliance.dto;

import java.time.LocalDate;
import java.util.UUID;

public record HolidayResponse(UUID id, UUID legalEntityId, LocalDate date, String name, boolean active) {
}

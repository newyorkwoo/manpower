package com.manpower.organizations.dto;

import java.util.UUID;

public record LegalEntityResponse(UUID id, String code, String name, boolean active) {
}

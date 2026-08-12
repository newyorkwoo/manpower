package com.manpower.organizations.dto;

import java.util.UUID;

public record DepartmentResponse(UUID id, UUID legalEntityId, String code, String name, UUID parentId, boolean active) {
}

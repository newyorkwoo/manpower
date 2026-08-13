package com.manpower.organizations.dto;

import java.util.UUID;

public record JobGroupResponse(UUID id, String code, String name, boolean active) {
}

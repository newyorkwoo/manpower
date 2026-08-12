package com.manpower.leave.dto;

import java.util.UUID;

public record LeaveTypeResponse(UUID id, String code, String name, boolean paid, boolean requiresApproval, boolean active) {
}

package com.manpower.accounts.dto;

import java.util.List;
import java.util.UUID;

public record MeResponse(
        UUID id,
        String employeeNo,
        List<String> activeRoles,
        boolean mfaEnabled,
        String privacyNoticeAckVersion,
        String privacyNoticeCurrentVersion) {
}

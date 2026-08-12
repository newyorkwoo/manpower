package com.manpower.accounts.dto;

import jakarta.validation.constraints.NotBlank;

public record PrivacyNoticeAckRequest(@NotBlank String version) {
}

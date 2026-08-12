package com.manpower.accounts.dto;

import jakarta.validation.constraints.NotBlank;

public record MfaConfirmRequest(@NotBlank String secret, @NotBlank String code) {
}

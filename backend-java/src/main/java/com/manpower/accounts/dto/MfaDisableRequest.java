package com.manpower.accounts.dto;

import jakarta.validation.constraints.NotBlank;

public record MfaDisableRequest(@NotBlank String password) {
}

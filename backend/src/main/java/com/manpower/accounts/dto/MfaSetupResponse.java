package com.manpower.accounts.dto;

public record MfaSetupResponse(String secret, String qrCodeDataUri) {
}

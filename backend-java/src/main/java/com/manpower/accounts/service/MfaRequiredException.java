package com.manpower.accounts.service;

/** Thrown when a login attempt for an MFA-enabled account is missing (or has a wrong) TOTP code. */
public class MfaRequiredException extends RuntimeException {

    public MfaRequiredException() {
        super("MFA code required");
    }
}

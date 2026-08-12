package com.manpower.common.exception;

/**
 * Base class for cross-module business-rule violations (insufficient leave balance,
 * out-of-scope location grant, ...). {@link GlobalExceptionHandler} converts any
 * subclass to a 400 {@code application/problem+json} response without needing to know
 * the concrete type -- mirrors the Django project's {@code DomainValidationError}.
 */
public class DomainValidationException extends RuntimeException {

    public DomainValidationException(String message) {
        super(message);
    }
}

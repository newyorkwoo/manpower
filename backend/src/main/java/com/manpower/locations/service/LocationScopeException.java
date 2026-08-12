package com.manpower.locations.service;

import com.manpower.common.exception.DomainValidationException;

public class LocationScopeException extends DomainValidationException {

    public LocationScopeException(String message) {
        super(message);
    }
}

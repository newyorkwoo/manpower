package com.manpower.reports.service;

public class DataExportRateLimitExceededException extends RuntimeException {

    public DataExportRateLimitExceededException(String message) {
        super(message);
    }
}

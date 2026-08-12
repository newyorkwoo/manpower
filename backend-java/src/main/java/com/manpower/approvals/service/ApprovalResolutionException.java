package com.manpower.approvals.service;

/** Thrown when no approver can be resolved at all; the caller converts this to a user-facing error. */
public class ApprovalResolutionException extends RuntimeException {

    public ApprovalResolutionException(String message) {
        super(message);
    }
}

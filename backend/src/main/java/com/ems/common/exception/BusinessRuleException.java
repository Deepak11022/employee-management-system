package com.ems.common.exception;

/**
 * Thrown when a business invariant would be violated (e.g. check-out before check-in).
 * Maps to HTTP 422 Unprocessable Entity / 400 Bad Request depending on semantics; we use 422.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}

package com.ems.common.exception;

/** Thrown when the authenticated user lacks permission for this operation. HTTP 403. */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}

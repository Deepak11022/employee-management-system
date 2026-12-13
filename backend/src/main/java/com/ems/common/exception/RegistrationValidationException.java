package com.ems.common.exception;

/** Registration validation failure mapped to HTTP 400. */
public class RegistrationValidationException extends RuntimeException {

    public RegistrationValidationException(String message) { super(message); }
}

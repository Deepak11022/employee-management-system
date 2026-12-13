package com.ems.common.exception;

/** Thrown when a uniqueness constraint or state conflict occurs (duplicates, overlaps). HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

package com.clinic.exception;

/**
 * Thrown when a request is valid on its own but cannot be done because of the CURRENT state of the data
 * (a pet that still has vaccination records, an owner that still has pets, a vaccine that is out of stock).
 * The GlobalExceptionHandler turns it into HTTP 409 Conflict.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

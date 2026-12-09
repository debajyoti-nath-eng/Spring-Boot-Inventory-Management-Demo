package com.example.inventory.exception;

/**
 * Thrown when an operation that must be protected against lost updates is called without an
 * {@code If-Match} header. Mapped to <b>HTTP 428 Precondition Required</b> (RFC 6585).
 */
public class PreconditionRequiredException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** @param message client-safe explanation */
    public PreconditionRequiredException(String message) {
        super(message);
    }
}

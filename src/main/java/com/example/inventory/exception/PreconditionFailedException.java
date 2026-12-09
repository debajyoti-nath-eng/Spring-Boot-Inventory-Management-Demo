package com.example.inventory.exception;

/**
 * Thrown when the client's {@code If-Match} header does not match the resource's current {@code ETag},
 * i.e. the client tried to change a version it has not seen. Mapped to
 * <b>HTTP 412 Precondition Failed</b>; the client should GET the resource again and retry.
 */
public class PreconditionFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param expected version the client sent in {@code If-Match}
     * @param actual   current version on the server
     */
    public PreconditionFailedException(long expected, long actual) {
        super("If-Match version " + expected + " does not match current version " + actual);
    }

    /** @param message client-safe explanation */
    public PreconditionFailedException(String message) {
        super(message);
    }
}

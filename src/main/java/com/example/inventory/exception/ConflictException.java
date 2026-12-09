package com.example.inventory.exception;

/**
 * Thrown when a request conflicts with the current state, e.g. a duplicate SKU or deleting a category that
 * still has products. Mapped to <b>HTTP 409 Conflict</b>.
 */
public class ConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** @param message client-safe explanation (no internal details) */
    public ConflictException(String message) {
        super(message);
    }
}

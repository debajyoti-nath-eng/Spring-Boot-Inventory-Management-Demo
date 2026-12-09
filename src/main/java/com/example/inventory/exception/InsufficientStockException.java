package com.example.inventory.exception;

/**
 * Thrown when an issue or transfer asks for more units than the warehouse holds, or a receipt would exceed
 * the warehouse capacity. Mapped to <b>HTTP 409 Conflict</b>: the request is valid but the current stock
 * level does not allow it.
 */
public class InsufficientStockException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** @param message client-safe explanation, e.g. "Only 5 units available" */
    public InsufficientStockException(String message) {
        super(message);
    }
}

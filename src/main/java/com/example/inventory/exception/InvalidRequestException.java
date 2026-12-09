package com.example.inventory.exception;

/**
 * Thrown for a request that is syntactically valid but semantically wrong in a way Bean Validation cannot
 * express, e.g. sorting by an unknown property or a malformed CSV upload. Mapped to
 * <b>HTTP 400 Bad Request</b>.
 */
public class InvalidRequestException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** @param message client-safe explanation */
    public InvalidRequestException(String message) {
        super(message);
    }
}

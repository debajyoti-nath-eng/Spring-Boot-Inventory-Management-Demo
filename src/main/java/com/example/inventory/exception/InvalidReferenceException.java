package com.example.inventory.exception;

/**
 * Thrown when a well-formed request body references something that does not exist, e.g.
 * {@code "categoryId": 999}. Mapped to <b>HTTP 422 Unprocessable Content</b>: the URL is fine (so not 404)
 * and the syntax is fine (so not 400), but the content cannot be processed.
 */
public class InvalidReferenceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param field the request field holding the bad reference
     * @param value the value that did not resolve
     */
    public InvalidReferenceException(String field, Object value) {
        super("'" + field + "' refers to a resource that does not exist: " + value);
    }
}

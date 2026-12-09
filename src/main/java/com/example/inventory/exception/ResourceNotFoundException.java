package com.example.inventory.exception;

/**
 * Thrown when a resource addressed by the URL does not exist. Mapped to <b>HTTP 404 Not Found</b> by
 * {@link GlobalExceptionHandler}.
 */
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param resource resource type, e.g. "Product"
     * @param id       the id that was not found
     */
    public ResourceNotFoundException(String resource, Object id) {
        super(resource + " with id " + id + " was not found");
    }
}

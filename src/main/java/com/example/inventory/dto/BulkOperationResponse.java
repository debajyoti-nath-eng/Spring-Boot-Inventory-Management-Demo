package com.example.inventory.dto;

/**
 * Result of a bulk UPDATE / DELETE: such statements bypass the persistence context and only report how
 * many rows they touched.
 *
 * @param operation what was done, e.g. {@code price-adjustment}
 * @param affected  number of rows changed or deleted
 */
public record BulkOperationResponse(String operation, int affected) {
}

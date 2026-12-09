package com.example.inventory.repository;

import java.time.Instant;

/**
 * Bulk operations on the stock journal (implemented with the Criteria API by
 * {@link StockMovementRepositoryImpl}).
 */
public interface StockMovementRepositoryCustom {

    /**
     * <b>{@code CriteriaDelete}</b>: deletes all movements that occurred before {@code cutoff} in one SQL
     * DELETE, without loading them.
     *
     * @param cutoff exclusive upper bound of {@code occurredAt}
     * @return number of rows deleted
     */
    int purgeOlderThan(Instant cutoff);
}

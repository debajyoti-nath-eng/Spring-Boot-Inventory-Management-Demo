package com.example.inventory.dto;

import com.example.inventory.entity.MovementType;
import java.time.Instant;

/**
 * Optional filters for {@code GET /stock-movements}; turned into Spring Data JPA {@code Specification}s.
 *
 * @param productId   only this product
 * @param warehouseId movements into <em>or</em> out of this warehouse
 * @param type        only this movement type
 * @param from        occurred at or after
 * @param to          occurred before
 */
public record StockMovementFilter(Long productId, Long warehouseId, MovementType type, Instant from, Instant to) {
}

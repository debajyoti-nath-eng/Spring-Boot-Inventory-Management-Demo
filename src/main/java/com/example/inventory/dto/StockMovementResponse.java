package com.example.inventory.dto;

import com.example.inventory.entity.MovementType;
import java.time.Instant;

/**
 * One stock journal entry.
 *
 * @param id              movement id
 * @param type            IN, OUT, TRANSFER or ADJUSTMENT
 * @param productId       product id
 * @param sku             product SKU
 * @param fromWarehouseId source warehouse (OUT, TRANSFER, negative ADJUSTMENT)
 * @param toWarehouseId   target warehouse (IN, TRANSFER, positive ADJUSTMENT)
 * @param quantity        units (signed for ADJUSTMENT)
 * @param reference       external reference
 * @param note            free text
 * @param performedBy     operator name from the {@code X-Operator} header (not authenticated)
 * @param occurredAt      when it happened
 */
public record StockMovementResponse(Long id, MovementType type, Long productId, String sku, Long fromWarehouseId,
                                    Long toWarehouseId, int quantity, String reference, String note,
                                    String performedBy, Instant occurredAt) {
}

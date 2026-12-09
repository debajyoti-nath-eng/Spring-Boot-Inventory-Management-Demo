package com.example.inventory.dto;

import java.time.Instant;

/**
 * Stock of one product in one warehouse.
 *
 * @param id            stock item id
 * @param productId     product id
 * @param sku           product SKU
 * @param productName   product name
 * @param warehouseId   warehouse id
 * @param warehouseCode warehouse code
 * @param quantity      units on hand
 * @param version       optimistic-locking version (send it back in {@code If-Match} to adjust)
 * @param updatedAt     last change
 */
public record StockItemResponse(Long id, Long productId, String sku, String productName, Long warehouseId,
                                String warehouseCode, int quantity, Long version, Instant updatedAt) {
}

package com.example.inventory.dto.report;

/**
 * A product whose total stock (over all warehouses) is below its re-order level.
 *
 * @param productId     product id
 * @param sku           SKU
 * @param name          name
 * @param reorderLevel  re-order threshold
 * @param totalQuantity units on hand over all warehouses (0 if there are none)
 */
public record LowStockProduct(Long productId, String sku, String name, Integer reorderLevel, Long totalQuantity) {
}

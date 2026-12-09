package com.example.inventory.dto.report;

import java.math.BigDecimal;

/**
 * A product ranked by the value of its stock. Built by a <b>JPQL constructor expression</b>
 * ({@code SELECT new ...ProductStockValue(...)}) in {@code StockItemRepository#topByStockValue}.
 *
 * @param productId  product id
 * @param sku        SKU
 * @param name       name
 * @param totalUnits units over all warehouses
 * @param stockValue units times unit price
 */
public record ProductStockValue(Long productId, String sku, String name, Long totalUnits, BigDecimal stockValue) {
}

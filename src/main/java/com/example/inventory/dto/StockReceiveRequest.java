package com.example.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /inventory/receipts} (goods in) and {@code POST /inventory/issues} (goods out).
 *
 * @param productId   product id
 * @param warehouseId warehouse id
 * @param quantity    units, 1 to 1,000,000
 * @param reference   optional external reference, e.g. a purchase- or sales-order number
 * @param note        optional free text
 */
public record StockReceiveRequest(
        @NotNull Long productId,
        @NotNull Long warehouseId,
        @NotNull @Positive @Max(1_000_000) Integer quantity,
        @Size(max = 100) String reference,
        @Size(max = 500) String note) {
}

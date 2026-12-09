package com.example.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /stock-items/{id}/quantity}: set the counted quantity after a physical stock count.
 * Protected by optimistic locking: the request must carry {@code If-Match} with the stock item's ETag.
 *
 * @param quantity counted units, 0 or more
 * @param reason   why the stock differs, e.g. "Annual count"
 */
public record StockAdjustmentRequest(
        @NotNull @PositiveOrZero @Max(1_000_000) Integer quantity,
        @NotBlank @Size(max = 500) String reason) {
}

package com.example.inventory.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /inventory/transfers}: move units between two warehouses in one transaction.
 *
 * <p><b>Bean Validation: cross-field rule with {@code @AssertTrue}.</b> {@link #isDistinctWarehouses()} is a
 * "virtual property" validated like a field, so "from == to" is rejected with HTTP 400.</p>
 *
 * @param productId       product id
 * @param fromWarehouseId source warehouse id
 * @param toWarehouseId   target warehouse id (must differ from the source)
 * @param quantity        units, 1 to 1,000,000
 * @param reference       optional external reference
 * @param note            optional free text
 */
public record StockTransferRequest(
        @NotNull Long productId,
        @NotNull Long fromWarehouseId,
        @NotNull Long toWarehouseId,
        @NotNull @Positive @Max(1_000_000) Integer quantity,
        @Size(max = 100) String reference,
        @Size(max = 500) String note) {

    /** @return {@code false} when both warehouse ids are set and equal */
    @JsonIgnore
    @AssertTrue(message = "fromWarehouseId and toWarehouseId must be different")
    public boolean isDistinctWarehouses() {
        return fromWarehouseId == null || !fromWarehouseId.equals(toWarehouseId);
    }
}

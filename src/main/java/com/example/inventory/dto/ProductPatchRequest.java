package com.example.inventory.dto;

import com.example.inventory.entity.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code PATCH /products/{id}}: a partial update; {@code null} fields are left unchanged.
 * The SKU is immutable and therefore not part of this request.
 *
 * @param name         new name
 * @param description  new description
 * @param unitPrice    new unit price
 * @param reorderLevel new re-order threshold
 * @param status       new status
 * @param categoryId   new category id
 */
public record ProductPatchRequest(
        @Size(min = 1, max = 150) String name,
        @Size(max = 1000) String description,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal unitPrice,
        @PositiveOrZero Integer reorderLevel,
        ProductStatus status,
        Long categoryId) {
}

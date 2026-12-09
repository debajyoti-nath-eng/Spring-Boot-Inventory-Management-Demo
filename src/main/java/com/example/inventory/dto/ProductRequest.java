package com.example.inventory.dto;

import com.example.inventory.entity.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Set;

/**
 * Body of {@code POST /products}, {@code PUT /products/{id}} and each element of {@code POST /products/bulk}.
 *
 * @param sku          unique SKU: three upper-case letters, a dash and four digits, e.g. {@code ELE-1001}
 * @param name         display name
 * @param description  optional description
 * @param unitPrice    price of one unit, 0 or more, at most 2 decimals
 * @param reorderLevel re-order threshold, 0 or more
 * @param status       optional; {@code ACTIVE} when omitted
 * @param categoryId   id of an existing category
 * @param supplierIds  optional ids of existing suppliers
 */
public record ProductRequest(
        @NotBlank @Pattern(regexp = "^[A-Z]{3}-\\d{4}$", message = "must look like ELE-1001") String sku,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal unitPrice,
        @NotNull @PositiveOrZero Integer reorderLevel,
        ProductStatus status,
        @NotNull Long categoryId,
        @Size(max = 20) Set<@NotNull Long> supplierIds) {
}

package com.example.inventory.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Body of {@code PATCH /products/prices}: change the price of many products with one SQL UPDATE
 * ({@code CriteriaUpdate}).
 *
 * @param categoryId optional; only products of this category (all ACTIVE products when {@code null})
 * @param percentage change in percent, from -90 to +500, e.g. {@code 10} = +10 %, {@code -5} = -5 %
 */
public record PriceAdjustmentRequest(
        Long categoryId,
        @NotNull @DecimalMin("-90") @DecimalMax("500") BigDecimal percentage) {
}

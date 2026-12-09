package com.example.inventory.dto;

import com.example.inventory.entity.ProductStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Body of {@code PATCH /products/status}: set the status of many products with one JPQL bulk UPDATE.
 *
 * @param productIds ids to change (1-100)
 * @param status     new status
 */
public record BulkStatusRequest(
        @NotEmpty @Size(max = 100) Set<@NotNull Long> productIds,
        @NotNull ProductStatus status) {
}

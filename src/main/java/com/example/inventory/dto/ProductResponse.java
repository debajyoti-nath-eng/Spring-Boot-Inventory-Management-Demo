package com.example.inventory.dto;

import com.example.inventory.entity.ProductStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A product as returned by the API. {@code suppliers} is filled only by single-product endpoints (it is
 * omitted from lists to avoid loading every supplier of every product).
 *
 * @param id             database id
 * @param sku            unique SKU
 * @param name           display name
 * @param description    description
 * @param unitPrice      price of one unit
 * @param reorderLevel   re-order threshold
 * @param status         life-cycle status
 * @param categoryId     category id
 * @param categoryName   category name
 * @param suppliers      linked suppliers, or {@code null} in lists
 * @param version        optimistic-locking version (also the {@code ETag})
 * @param createdAt      creation time
 * @param updatedAt      last update time
 * @param createdBy      who created it
 * @param lastModifiedBy who last changed it
 */
public record ProductResponse(Long id, String sku, String name, String description, BigDecimal unitPrice,
                              int reorderLevel, ProductStatus status, Long categoryId, String categoryName,
                              List<SupplierRef> suppliers, Long version, Instant createdAt, Instant updatedAt,
                              String createdBy, String lastModifiedBy) {

    /**
     * A short reference to a supplier inside a product.
     *
     * @param id   supplier id
     * @param code supplier code
     * @param name supplier name
     */
    public record SupplierRef(Long id, String code, String name) {
    }
}

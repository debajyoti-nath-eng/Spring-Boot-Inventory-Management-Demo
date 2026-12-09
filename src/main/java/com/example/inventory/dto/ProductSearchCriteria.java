package com.example.inventory.dto;

import com.example.inventory.entity.ProductStatus;
import java.math.BigDecimal;

/**
 * Optional filters for {@code GET /products}. Every {@code null} field means "do not filter on this";
 * {@code ProductRepositoryImpl#search} turns each non-null field into one Criteria API {@code Predicate}.
 *
 * @param name         case-insensitive "contains" match on the name
 * @param categoryId   only products of this category
 * @param supplierId   only products delivered by this supplier (join through the many-to-many)
 * @param warehouseId  only products with stock in this warehouse (join through stock items)
 * @param status       only products with this status
 * @param minPrice     unit price greater than or equal to
 * @param maxPrice     unit price less than or equal to
 * @param lowStockOnly {@code true}: only products whose total stock is below their re-order level (subquery)
 */
public record ProductSearchCriteria(String name, Long categoryId, Long supplierId, Long warehouseId,
                                    ProductStatus status, BigDecimal minPrice, BigDecimal maxPrice,
                                    Boolean lowStockOnly) {

    /** @return criteria with no filter at all */
    public static ProductSearchCriteria none() {
        return new ProductSearchCriteria(null, null, null, null, null, null, null, null);
    }
}

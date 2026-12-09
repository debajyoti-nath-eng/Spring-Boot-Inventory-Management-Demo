package com.example.inventory.dto.report;

import java.math.BigDecimal;

/**
 * Per-category aggregates. Built from a Criteria {@code Tuple} query with {@code GROUP BY} and
 * {@code HAVING} (see {@code ProductRepositoryImpl#categorySummary}).
 *
 * @param categoryId   category id
 * @param categoryName category name
 * @param productCount number of products
 * @param averagePrice average unit price
 * @param minPrice     lowest unit price
 * @param maxPrice     highest unit price
 */
public record CategorySummary(Long categoryId, String categoryName, Long productCount, Double averagePrice,
                              BigDecimal minPrice, BigDecimal maxPrice) {
}

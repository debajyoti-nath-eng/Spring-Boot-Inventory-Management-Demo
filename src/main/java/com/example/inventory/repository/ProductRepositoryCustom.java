package com.example.inventory.repository;

import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.dto.report.CategorySummary;
import com.example.inventory.dto.report.LowStockProduct;
import com.example.inventory.entity.Product;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Product queries written by hand with the <b>JPA / Hibernate Criteria API</b>.
 *
 * <p><b>Spring Data JPA feature: custom repository fragments.</b> Declare the extra methods in an interface
 * ({@code XxxRepositoryCustom}), implement them in a class named {@code XxxRepositoryImpl} that uses the
 * {@code EntityManager}, and let the main repository extend the interface. Callers see one repository.</p>
 */
public interface ProductRepositoryCustom {

    /**
     * Dynamic search: every non-null criterion becomes a {@code Predicate}; paging via
     * {@code setFirstResult/setMaxResults}; total via a separate count query.
     *
     * @param criteria filters (all optional)
     * @param pageable page, size and sort (sortable: id, sku, name, unitPrice, reorderLevel, status,
     *                 createdAt, categoryName)
     * @return one page of products with their category fetched
     */
    Page<Product> search(ProductSearchCriteria criteria, Pageable pageable);

    /**
     * Same filters as {@link #search} but unpaged, for the CSV export.
     *
     * @param criteria filters
     * @param sort     sort order
     * @return all matching products with their category fetched
     */
    List<Product> searchAll(ProductSearchCriteria criteria, Sort sort);

    /**
     * Loads one product with its category <em>and</em> suppliers in a single SELECT (fetch joins).
     *
     * @param id product id
     * @return the product, if any
     */
    Optional<Product> findDetailedById(Long id);

    /**
     * <b>{@code CriteriaUpdate}</b>: changes the price of all ACTIVE products (optionally of one category)
     * by a percentage, in one SQL UPDATE.
     *
     * @param categoryId optional category filter
     * @param percentage e.g. 10 for +10 %
     * @param auditor    value for {@code last_modified_by}
     * @return number of rows updated
     */
    int adjustPrices(Long categoryId, BigDecimal percentage, String auditor);

    /**
     * <b>Aggregates with {@code GROUP BY} / {@code HAVING} and a {@code Tuple} result.</b>
     *
     * @param minProducts only categories with at least this many products
     * @return per-category counts and price statistics, ordered by name
     */
    List<CategorySummary> categorySummary(long minProducts);

    /**
     * <b>Outer join + {@code GROUP BY} + {@code HAVING} + DTO projection</b>: ACTIVE products whose total
     * stock is below their re-order level.
     *
     * @return low-stock products, lowest stock first
     */
    List<LowStockProduct> findLowStock();

    /**
     * <b>{@code NOT EXISTS} subquery</b>: products with no unit in any warehouse.
     *
     * @return products without stock, ordered by SKU
     */
    List<Product> findWithoutStock();

    /**
     * <b>Manual JDBC batching with the {@code EntityManager}</b>: persists the products and every
     * {@code batchSize} entities calls {@code flush()} (send the batch) and {@code clear()} (free memory).
     *
     * @param products  new products
     * @param batchSize flush interval, e.g. 50 (should match {@code hibernate.jdbc.batch_size})
     * @return the persisted products (detached if a clear happened after them)
     */
    List<Product> persistInBatches(List<Product> products, int batchSize);
}

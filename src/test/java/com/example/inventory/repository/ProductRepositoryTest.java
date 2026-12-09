package com.example.inventory.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.inventory.config.JpaConfig;
import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.dto.report.CategorySummary;
import com.example.inventory.dto.report.LowStockProduct;
import com.example.inventory.entity.Category;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.exception.InvalidRequestException;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * <b>Repository slice test</b> of {@link ProductRepository} and its Criteria API fragment
 * {@link ProductRepositoryImpl}.
 *
 * <p>{@code @DataJpaTest} starts only JPA: entities, repositories, Flyway (so the seed data from
 * {@code V2__seed_data.sql} is present) and an embedded H2 database. Every test runs in a transaction that
 * is rolled back afterwards, so tests cannot affect each other. {@code @Import(JpaConfig.class)} switches
 * on auditing, which the NOT NULL {@code created_at} column needs.</p>
 *
 * <p>Seed data used below: 8 products in 3 categories; low stock = ELE-1002, ELE-1003, OFF-2002, FUR-3002;
 * OFF-2003 (DISCONTINUED) has no stock at all.</p>
 */
@DataJpaTest
@Import(JpaConfig.class)
class ProductRepositoryTest {

    @Autowired
    private ProductRepository products;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private EntityManager em;

    private static ProductSearchCriteria criteria(String name, Long categoryId, Long supplierId, Long warehouseId,
                                                  ProductStatus status, String min, String max, Boolean lowStock) {
        return new ProductSearchCriteria(name, categoryId, supplierId, warehouseId, status,
                min == null ? null : new BigDecimal(min), max == null ? null : new BigDecimal(max), lowStock);
    }

    private static List<String> skus(Page<Product> page) {
        return page.getContent().stream().map(Product::getSku).toList();
    }

    @Test
    void searchWithoutFiltersPagesAndCounts() {
        Page<Product> page = products.search(ProductSearchCriteria.none(), PageRequest.of(0, 3, Sort.by("sku")));

        assertThat(page.getTotalElements()).isEqualTo(8);
        assertThat(page.getTotalPages()).isEqualTo(3);
        assertThat(skus(page)).containsExactly("ELE-1001", "ELE-1002", "ELE-1003");
        // the category was fetch-joined: initialised without an extra query
        assertThat(Hibernate.isInitialized(page.getContent().get(0).getCategory())).isTrue();
    }

    @Test
    void searchCombinesNameCategoryStatusAndPriceRange() {
        Page<Product> page = products.search(criteria("B", 1L, null, null, ProductStatus.ACTIVE, "30", "100", null),
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "unitPrice")));

        assertThat(skus(page)).containsExactly("ELE-1003", "ELE-1002");
    }

    @Test
    void searchEscapesLikeWildcards() {
        assertThat(products.search(criteria("%", null, null, null, null, null, null, null), Pageable.unpaged()))
                .isEmpty();
    }

    @Test
    void searchBySupplierJoinsTheManyToMany() {
        Page<Product> page = products.search(criteria(null, null, 2L, null, null, null, null, null),
                PageRequest.of(0, 10, Sort.by("categoryName", "sku")));

        assertThat(skus(page)).containsExactly("ELE-1001", "ELE-1003", "OFF-2001", "OFF-2002");
        assertThat(page.getTotalElements()).isEqualTo(4);
    }

    @Test
    void searchByWarehouseUsesExistsSubquery() {
        Page<Product> page = products.search(criteria(null, null, null, 3L, null, null, null, null),
                PageRequest.of(0, 10, Sort.by("sku")));

        assertThat(skus(page)).containsExactly("FUR-3002", "OFF-2001");
    }

    @Test
    void searchLowStockUsesCorrelatedSumSubquery() {
        Page<Product> page = products.search(criteria(null, null, null, null, ProductStatus.ACTIVE, null, null, true),
                PageRequest.of(0, 10, Sort.by("sku")));

        assertThat(skus(page)).containsExactly("ELE-1002", "ELE-1003", "FUR-3002", "OFF-2002");
    }

    @Test
    void searchRejectsUnknownSortProperty() {
        assertThatThrownBy(() -> products.search(ProductSearchCriteria.none(), PageRequest.of(0, 5, Sort.by("price"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("price");
    }

    @Test
    void searchAllIsUnpagedForTheExport() {
        List<Product> all = products.searchAll(criteria(null, 2L, null, null, null, null, null, null), Sort.by("sku"));

        assertThat(all).extracting(Product::getSku).containsExactly("OFF-2001", "OFF-2002", "OFF-2003");
    }

    @Test
    void findDetailedByIdFetchesCategoryAndSuppliers() {
        Product p = products.findDetailedById(1L).orElseThrow();

        assertThat(Hibernate.isInitialized(p.getSuppliers())).isTrue();
        assertThat(p.getSuppliers()).extracting("code").containsExactlyInAnyOrder("SUP-ACME", "SUP-GLOBEX");
        assertThat(p.getCategory().getName()).isEqualTo("Electronics");
        assertThat(products.findDetailedById(999L)).isEmpty();
    }

    @Test
    void criteriaUpdateAdjustsPricesOfActiveProductsInOneCategory() {
        int updated = products.adjustPrices(2L, new BigDecimal("10"), "test");
        em.clear();   // bulk updates bypass the persistence context: reload from the database

        assertThat(updated).isEqualTo(2);   // OFF-2001 and OFF-2002; OFF-2003 is DISCONTINUED
        Product paper = products.findBySku("OFF-2001").orElseThrow();
        assertThat(paper.getUnitPrice()).isEqualByComparingTo("6.04");   // 5.49 * 1.10 = 6.039 -> 6.04
        assertThat(paper.getVersion()).isEqualTo(1L);
        assertThat(paper.getLastModifiedBy()).isEqualTo("test");
        assertThat(products.findBySku("OFF-2003").orElseThrow().getUnitPrice()).isEqualByComparingTo("12.00");
    }

    @Test
    void jpqlBulkUpdateChangesStatusAndBumpsVersion() {
        int updated = products.updateStatus(Set.of(1L, 2L, 6L), ProductStatus.DISCONTINUED, Instant.now(), "test");

        assertThat(updated).isEqualTo(2);   // product 6 already DISCONTINUED
        assertThat(products.findById(1L).orElseThrow().getStatus()).isEqualTo(ProductStatus.DISCONTINUED);
        assertThat(products.findById(1L).orElseThrow().getVersion()).isEqualTo(1L);
    }

    @Test
    void categorySummaryGroupsAndFiltersWithHaving() {
        List<CategorySummary> all = products.categorySummary(1);
        List<CategorySummary> big = products.categorySummary(3);

        assertThat(all).extracting(CategorySummary::categoryName)
                .containsExactly("Electronics", "Furniture", "Office Supplies");
        assertThat(big).extracting(CategorySummary::categoryName).containsExactly("Electronics", "Office Supplies");
        CategorySummary electronics = all.get(0);
        assertThat(electronics.productCount()).isEqualTo(3);
        assertThat(electronics.minPrice()).isEqualByComparingTo("24.99");
        assertThat(electronics.maxPrice()).isEqualByComparingTo("89.00");
        assertThat(electronics.averagePrice()).isBetween(51.16, 51.17);
    }

    @Test
    void lowStockUsesLeftJoinGroupByHaving() {
        List<LowStockProduct> low = products.findLowStock();

        assertThat(low).extracting(LowStockProduct::sku).containsExactly("FUR-3002", "ELE-1003", "ELE-1002", "OFF-2002");
        assertThat(low.get(0).totalQuantity()).isEqualTo(2L);
    }

    @Test
    void withoutStockUsesNotExists() {
        assertThat(products.findWithoutStock()).extracting(Product::getSku).containsExactly("OFF-2003");
    }

    @Test
    void persistInBatchesInsertsManyRows() {
        Category furniture = categories.findById(3L).orElseThrow();
        List<Product> batch = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            batch.add(new Product("BAT-%04d".formatted(i), "Batch " + i, BigDecimal.ONE, 0, furniture));
        }

        products.persistInBatches(batch, 50);

        assertThat(products.count()).isEqualTo(128);
        assertThat(batch).allSatisfy(p -> assertThat(p.getId()).isGreaterThan(1000L));
    }

    @Test
    void derivedQueries() {
        assertThat(products.existsBySku("ELE-1001")).isTrue();
        assertThat(products.findByCategoryId(3L, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(products.findBySupplierId(3L)).extracting(Product::getSku).containsExactly("OFF-2001", "OFF-2003");
        assertThat(categories.countProducts(1L)).isEqualTo(3);
        assertThat(categories.existsByNameIgnoreCaseAndIdNot("electronics", 2L)).isTrue();
    }
}

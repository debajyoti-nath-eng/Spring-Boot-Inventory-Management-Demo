package com.example.inventory.repository;

import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.dto.report.CategorySummary;
import com.example.inventory.dto.report.LowStockProduct;
import com.example.inventory.entity.Category;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.entity.StockItem;
import com.example.inventory.entity.Supplier;
import com.example.inventory.exception.InvalidRequestException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.CriteriaUpdate;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Fetch;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;

/**
 * Criteria API implementation of {@link ProductRepositoryCustom}.
 *
 * <p><b>The Criteria API in five objects</b> (all type-safe Java, no JPQL strings):</p>
 * <ol>
 *   <li>{@link CriteriaBuilder} {@code cb}: factory for queries, predicates ({@code cb.equal},
 *       {@code cb.like} ...), expressions ({@code cb.sum}, {@code cb.coalesce} ...) and orders;</li>
 *   <li>{@link CriteriaQuery}{@code <T>}: the SELECT statement, {@code T} being the result type
 *       (an entity, {@code Long}, {@code Tuple} or a DTO);</li>
 *   <li>{@link Root}{@code <Product>} {@code p}: the FROM clause, the starting point of every path
 *       ({@code p.get("name")});</li>
 *   <li>{@link Join} / {@link Fetch}: {@code p.join("suppliers")} joins to filter on the other side;
 *       {@code p.fetch("category")} additionally <em>loads</em> the association in the same SELECT;</li>
 *   <li>{@link Predicate}s combined into the WHERE clause, {@link Order}s for ORDER BY.</li>
 * </ol>
 *
 * <p>Attribute names are written as strings here to keep the build simple; the Hibernate JPA static
 * metamodel generator ({@code Product_.name}) would make them compile-time checked.</p>
 *
 * <p>This class is found by Spring Data because of its name ({@code ProductRepository} + {@code Impl}); it
 * needs no annotation. The {@code EntityManager} is a thread-safe proxy bound to the current transaction.</p>
 */
public class ProductRepositoryImpl implements ProductRepositoryCustom {

    private static final String CATEGORY = "category";
    private static final String STATUS = "status";
    private static final String UNIT_PRICE = "unitPrice";
    private static final String PRODUCT = "product";
    private static final String QUANTITY = "quantity";

    @PersistenceContext
    private EntityManager em;

    /** Used by Spring (field injection of the shared EntityManager). */
    public ProductRepositoryImpl() {
    }

    /**
     * Constructor for tests.
     *
     * @param em entity manager
     */
    ProductRepositoryImpl(EntityManager em) {
        this.em = em;
    }

    @Override
    public Page<Product> search(ProductSearchCriteria criteria, Pageable pageable) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        // 1) the data query: SELECT DISTINCT p FROM Product p JOIN FETCH p.category ... WHERE ... ORDER BY ...
        CriteriaQuery<Product> query = cb.createQuery(Product.class);
        Root<Product> p = query.from(Product.class);
        p.fetch(CATEGORY, JoinType.INNER);
        query.select(p)
                .distinct(criteria.supplierId() != null)   // the supplier join could duplicate rows
                .where(predicates(cb, query, p, criteria).toArray(Predicate[]::new))
                .orderBy(orders(cb, p, pageable.getSort()));

        TypedQuery<Product> typed = em.createQuery(query);
        if (pageable.isPaged()) {
            typed.setFirstResult((int) pageable.getOffset());   // OFFSET
            typed.setMaxResults(pageable.getPageSize());        // LIMIT
        }
        List<Product> content = typed.getResultList();

        // 2) the count query, run only when needed (e.g. not when the first page is already incomplete)
        return PageableExecutionUtils.getPage(content, pageable, () -> count(criteria));
    }

    @Override
    public List<Product> searchAll(ProductSearchCriteria criteria, Sort sort) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Product> query = cb.createQuery(Product.class);
        Root<Product> p = query.from(Product.class);
        p.fetch(CATEGORY);
        query.select(p)
                .distinct(criteria.supplierId() != null)
                .where(predicates(cb, query, p, criteria).toArray(Predicate[]::new))
                .orderBy(orders(cb, p, sort));
        return em.createQuery(query).getResultList();
    }

    /** SELECT COUNT(DISTINCT p) FROM Product p ... WHERE (same predicates, no fetch, no order). */
    private long count(ProductSearchCriteria criteria) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Product> p = query.from(Product.class);
        query.select(cb.countDistinct(p))
                .where(predicates(cb, query, p, criteria).toArray(Predicate[]::new));
        return em.createQuery(query).getSingleResult();
    }

    /**
     * Builds the WHERE clause. Each optional criterion adds one predicate; together they are AND-ed.
     * Takes {@link AbstractQuery} so the same code serves the data query and the count query.
     */
    private List<Predicate> predicates(CriteriaBuilder cb, AbstractQuery<?> query, Root<Product> p,
                                       ProductSearchCriteria c) {
        List<Predicate> predicates = new ArrayList<>();
        if (c.name() != null && !c.name().isBlank()) {
            // LIKE with escaped wildcards, so a user typing "%" or "_" searches for those characters
            String pattern = "%" + escapeLike(c.name().trim().toLowerCase(Locale.ROOT)) + "%";
            predicates.add(cb.like(cb.lower(p.get("name")), pattern, '\\'));
        }
        if (c.categoryId() != null) {
            predicates.add(cb.equal(p.get(CATEGORY).get("id"), c.categoryId()));
        }
        if (c.supplierId() != null) {
            // INNER JOIN across the @ManyToMany join table
            Join<Product, Supplier> s = p.join("suppliers", JoinType.INNER);
            predicates.add(cb.equal(s.get("id"), c.supplierId()));
        }
        if (c.warehouseId() != null) {
            // EXISTS (SELECT 1 FROM StockItem si WHERE si.product = p AND si.warehouse.id = ? AND si.quantity > 0)
            Subquery<Integer> sub = query.subquery(Integer.class);
            Root<StockItem> si = sub.from(StockItem.class);
            sub.select(cb.literal(1)).where(
                    cb.equal(si.get(PRODUCT), p),
                    cb.equal(si.get("warehouse").get("id"), c.warehouseId()),
                    cb.gt(si.get(QUANTITY), 0));
            predicates.add(cb.exists(sub));
        }
        if (c.status() != null) {
            predicates.add(cb.equal(p.get(STATUS), c.status()));
        }
        if (c.minPrice() != null) {
            predicates.add(cb.greaterThanOrEqualTo(p.get(UNIT_PRICE), c.minPrice()));
        }
        if (c.maxPrice() != null) {
            predicates.add(cb.lessThanOrEqualTo(p.get(UNIT_PRICE), c.maxPrice()));
        }
        if (Boolean.TRUE.equals(c.lowStockOnly())) {
            // correlated scalar subquery: (SELECT COALESCE(SUM(si.quantity), 0) ...) < p.reorderLevel
            predicates.add(cb.lt(totalQuantitySubquery(cb, query, p), p.get("reorderLevel")));
        }
        return predicates;
    }

    private static Subquery<Long> totalQuantitySubquery(CriteriaBuilder cb, AbstractQuery<?> query,
                                                        Root<Product> p) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<StockItem> si = sub.from(StockItem.class);
        sub.select(cb.coalesce(cb.sumAsLong(si.get(QUANTITY)), 0L))
                .where(cb.equal(si.get(PRODUCT), p));
        return sub;
    }

    /**
     * Translates Spring Data's {@link Sort} into Criteria {@link Order}s. Only white-listed properties are
     * accepted, so a client cannot sort by an arbitrary (or non-existent) path.
     */
    private static List<Order> orders(CriteriaBuilder cb, Root<Product> p, Sort sort) {
        List<Order> orders = new ArrayList<>();
        for (Sort.Order o : sort) {
            Path<?> path = switch (o.getProperty()) {
                case "id", "sku", "name", UNIT_PRICE, "reorderLevel", STATUS, "createdAt", "updatedAt" ->
                        p.get(o.getProperty());
                case "categoryName" -> p.get(CATEGORY).get("name");
                default -> throw new InvalidRequestException("Cannot sort by '" + o.getProperty() + "'.");
            };
            orders.add(o.isAscending() ? cb.asc(path) : cb.desc(path));
        }
        if (orders.isEmpty()) {
            orders.add(cb.asc(p.get("id")));   // stable default order: paging without ORDER BY is undefined
        }
        return orders;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public Optional<Product> findDetailedById(Long id) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Product> query = cb.createQuery(Product.class);
        Root<Product> p = query.from(Product.class);
        p.fetch(CATEGORY, JoinType.INNER);
        p.fetch("suppliers", JoinType.LEFT);   // LEFT: products without suppliers must still be found
        query.select(p).distinct(true).where(cb.equal(p.get("id"), id));
        return em.createQuery(query).getResultStream().findFirst();
    }

    @Override
    public int adjustPrices(Long categoryId, BigDecimal percentage, String auditor) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaUpdate<Product> update = cb.createCriteriaUpdate(Product.class);
        Root<Product> p = update.from(Product.class);

        BigDecimal factor = BigDecimal.ONE.add(percentage.movePointLeft(2)).setScale(6, RoundingMode.HALF_UP);
        Expression<BigDecimal> newPrice = cb.function("ROUND", BigDecimal.class,
                cb.prod(p.get(UNIT_PRICE), factor), cb.literal(2));

        // UPDATE product SET unit_price = ROUND(unit_price * ?, 2), version = version + 1, ... WHERE ...
        update.set(p.<BigDecimal>get(UNIT_PRICE), newPrice)
                .set(p.<Long>get("version"), cb.sum(p.get("version"), 1L))
                .set(p.<Instant>get("updatedAt"), Instant.now())
                .set(p.<String>get("lastModifiedBy"), auditor);

        List<Predicate> where = new ArrayList<>();
        where.add(cb.equal(p.get(STATUS), ProductStatus.ACTIVE));
        if (categoryId != null) {
            where.add(cb.equal(p.get(CATEGORY).get("id"), categoryId));
        }
        update.where(where.toArray(Predicate[]::new));
        return em.createQuery(update).executeUpdate();
    }

    @Override
    public List<CategorySummary> categorySummary(long minProducts) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Product> p = query.from(Product.class);
        Join<Product, Category> c = p.join(CATEGORY);

        Expression<Long> count = cb.count(p);
        // multiselect + alias: each selection can be read back from the Tuple by alias
        query.multiselect(
                        c.get("id").alias("id"),
                        c.get("name").alias("name"),
                        count.alias("productCount"),
                        cb.avg(p.get(UNIT_PRICE)).alias("avgPrice"),
                        cb.min(p.<BigDecimal>get(UNIT_PRICE)).alias("minPrice"),
                        cb.max(p.<BigDecimal>get(UNIT_PRICE)).alias("maxPrice"))
                .groupBy(c.get("id"), c.get("name"))
                .having(cb.greaterThanOrEqualTo(count, minProducts))
                .orderBy(cb.asc(c.get("name")));

        return em.createQuery(query).getResultList().stream()
                .map(t -> new CategorySummary(
                        t.get("id", Long.class),
                        t.get("name", String.class),
                        t.get("productCount", Long.class),
                        t.get("avgPrice", Double.class),
                        t.get("minPrice", BigDecimal.class),
                        t.get("maxPrice", BigDecimal.class)))
                .toList();
    }

    @Override
    public List<LowStockProduct> findLowStock() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<LowStockProduct> query = cb.createQuery(LowStockProduct.class);
        Root<Product> p = query.from(Product.class);
        Join<Product, StockItem> si = p.join("stockItems", JoinType.LEFT);   // keep products with no stock

        Expression<Long> total = cb.coalesce(cb.sumAsLong(si.get(QUANTITY)), 0L);
        // SELECT new LowStockProduct(p.id, p.sku, p.name, p.reorderLevel, COALESCE(SUM(si.quantity), 0))
        query.select(cb.construct(LowStockProduct.class,
                        p.get("id"), p.get("sku"), p.get("name"), p.get("reorderLevel"), total))
                .where(cb.equal(p.get(STATUS), ProductStatus.ACTIVE))
                .groupBy(p.get("id"), p.get("sku"), p.get("name"), p.get("reorderLevel"))
                .having(cb.lt(total, p.get("reorderLevel")))
                .orderBy(cb.asc(total), cb.asc(p.get("sku")));
        return em.createQuery(query).getResultList();
    }

    @Override
    public List<Product> findWithoutStock() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Product> query = cb.createQuery(Product.class);
        Root<Product> p = query.from(Product.class);
        p.fetch(CATEGORY);

        Subquery<Long> sub = query.subquery(Long.class);
        Root<StockItem> si = sub.from(StockItem.class);
        sub.select(si.get("id")).where(cb.equal(si.get(PRODUCT), p), cb.gt(si.get(QUANTITY), 0));

        query.select(p).where(cb.not(cb.exists(sub))).orderBy(cb.asc(p.get("sku")));
        return em.createQuery(query).getResultList();
    }

    @Override
    public List<Product> persistInBatches(List<Product> products, int batchSize) {
        for (int i = 0; i < products.size(); i++) {
            em.persist(products.get(i));
            if ((i + 1) % batchSize == 0) {
                em.flush();   // send the INSERT batch to the database
                em.clear();   // detach, so the persistence context does not grow without bound
            }
        }
        em.flush();
        return products;
    }
}

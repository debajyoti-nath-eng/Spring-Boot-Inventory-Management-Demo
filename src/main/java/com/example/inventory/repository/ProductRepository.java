package com.example.inventory.repository;

import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Product}.
 *
 * <p>It combines three styles in one interface:</p>
 * <ol>
 *   <li>generated CRUD from {@link JpaRepository};</li>
 *   <li>derived queries and {@code @Query} JPQL below;</li>
 *   <li><b>custom Criteria API code</b> from {@link ProductRepositoryCustom}: Spring Data finds the class
 *       {@code ProductRepositoryImpl} (interface name + {@code Impl}) and delegates those methods to it.</li>
 * </ol>
 */
public interface ProductRepository extends JpaRepository<Product, Long>, ProductRepositoryCustom {

    /**
     * @param sku SKU
     * @return the product, if any
     */
    Optional<Product> findBySku(String sku);

    /**
     * @param sku SKU
     * @return {@code true} if the SKU is taken
     */
    boolean existsBySku(String sku);

    /**
     * Derived query plus <b>{@code @EntityGraph}</b>: the category is loaded in the same SELECT (a fetch
     * join), avoiding the "N+1 selects" problem when the DTO reads {@code product.getCategory()}.
     *
     * @param categoryId category id
     * @param pageable   page, size and sort
     * @return one page of products
     */
    @EntityGraph(attributePaths = "category")
    Page<Product> findByCategoryId(Long categoryId, Pageable pageable);

    /**
     * JPQL with an explicit {@code join fetch} and a plain {@code join} over the many-to-many.
     *
     * @param supplierId supplier id
     * @return products delivered by the supplier, ordered by SKU
     */
    @Query("select p from Product p join fetch p.category join p.suppliers s where s.id = :supplierId order by p.sku")
    List<Product> findBySupplierId(@Param("supplierId") Long supplierId);

    /**
     * <b>Bulk JPQL UPDATE with {@code @Modifying}.</b> One SQL statement changes many rows without loading
     * them. Because it bypasses the persistence context:
     * <ul>
     *   <li>auditing and {@code @Version} are <em>not</em> applied automatically, so the query bumps the
     *       version and sets the audit columns itself;</li>
     *   <li>{@code clearAutomatically = true} empties the persistence context afterwards so no stale entity
     *       is read later in the same transaction; {@code flushAutomatically = true} writes pending changes
     *       first.</li>
     * </ul>
     *
     * @param ids    product ids
     * @param status new status
     * @param now    timestamp for {@code updated_at}
     * @param by     auditor for {@code last_modified_by}
     * @return number of rows updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Product p
               set p.status = :status, p.version = p.version + 1, p.updatedAt = :now, p.lastModifiedBy = :by
             where p.id in :ids and p.status <> :status
            """)
    int updateStatus(@Param("ids") Collection<Long> ids, @Param("status") ProductStatus status,
                     @Param("now") Instant now, @Param("by") String by);
}

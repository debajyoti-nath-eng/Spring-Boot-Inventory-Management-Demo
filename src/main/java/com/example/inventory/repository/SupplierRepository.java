package com.example.inventory.repository;

import com.example.inventory.entity.Supplier;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Supplier}: derived queries with paging and JPQL joins over the many-to-many.
 */
public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    /**
     * Derived query with paging: Spring adds {@code LIMIT/OFFSET} and runs a second {@code count} query.
     *
     * @param active   active flag
     * @param pageable page, size and sort
     * @return one page of suppliers
     */
    Page<Supplier> findByActive(boolean active, Pageable pageable);

    /**
     * Derived query: {@code where lower(name) like lower('%' || ?1 || '%')} with paging.
     *
     * @param name     text the name must contain
     * @param pageable page, size and sort
     * @return one page of suppliers
     */
    Page<Supplier> findByNameContainingIgnoreCase(String name, Pageable pageable);

    /**
     * @param code supplier code
     * @return {@code true} if the code is taken
     */
    boolean existsByCode(String code);

    /**
     * @param code supplier code
     * @param id   id of the supplier being updated
     * @return {@code true} if another supplier has that code
     */
    boolean existsByCodeAndIdNot(String code, Long id);

    /**
     * JPQL join across the {@code @ManyToMany}: suppliers of one product.
     *
     * @param productId product id
     * @return suppliers ordered by code
     */
    @Query("select s from Supplier s join s.products p where p.id = :productId order by s.code")
    List<Supplier> findByProductId(@Param("productId") Long productId);

    /**
     * @param supplierId supplier id
     * @return number of products linked to the supplier
     */
    @Query("select count(p) from Product p join p.suppliers s where s.id = :supplierId")
    long countProducts(@Param("supplierId") Long supplierId);
}

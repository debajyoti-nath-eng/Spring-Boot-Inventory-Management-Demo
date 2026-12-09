package com.example.inventory.repository;

import com.example.inventory.entity.StockMovement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link StockMovement}.
 *
 * <p><b>Spring Data JPA feature: {@link JpaSpecificationExecutor}.</b> Adds
 * {@code findAll(Specification, Pageable)}: callers compose small reusable Criteria predicates
 * ({@link StockMovementSpecifications}) with {@code and()} / {@code or()}, and Spring runs the query plus
 * the count query.</p>
 */
public interface StockMovementRepository extends JpaRepository<StockMovement, Long>,
        JpaSpecificationExecutor<StockMovement>, StockMovementRepositoryCustom {

    /**
     * Overridden only to add an {@code @EntityGraph}, so each movement's product is fetched in the same query.
     *
     * @param spec     filter (may be {@code null} for "all")
     * @param pageable page, size and sort
     * @return one page of movements
     */
    @Override
    @EntityGraph(attributePaths = {"product", "fromWarehouse", "toWarehouse"})
    Page<StockMovement> findAll(Specification<StockMovement> spec, Pageable pageable);

    /**
     * @param id movement id
     * @return the movement with its product, if any
     */
    @EntityGraph(attributePaths = "product")
    Optional<StockMovement> findWithProductById(Long id);

    /**
     * @param productId product id
     * @return {@code true} if the product has any movement history
     */
    boolean existsByProductId(Long productId);

    /**
     * Result row of {@link #movementTotals}: a Spring Data <b>interface projection</b>. Spring creates a
     * proxy whose getters read the columns with the same alias.
     */
    interface MovementTotals {
        /** @return movement type (column alias {@code type}) */
        String getType();

        /** @return number of movements (alias {@code movementCount}) */
        long getMovementCount();

        /** @return sum of quantities (alias {@code totalQuantity}) */
        long getTotalQuantity();
    }

    /**
     * <b>Native SQL query</b> ({@code nativeQuery = true}): plain SQL on tables and columns, useful for
     * vendor-specific SQL or hand-tuned reports. Aliases are quoted so PostgreSQL keeps their case.
     *
     * @param from inclusive start
     * @param to   exclusive end
     * @return one row per movement type
     */
    @Query(value = """
            SELECT m.movement_type AS "type",
                   COUNT(*) AS "movementCount",
                   COALESCE(SUM(m.quantity), 0) AS "totalQuantity"
              FROM stock_movement m
             WHERE m.occurred_at >= :from AND m.occurred_at < :to
             GROUP BY m.movement_type
             ORDER BY m.movement_type
            """, nativeQuery = true)
    List<MovementTotals> movementTotals(@Param("from") Instant from, @Param("to") Instant to);
}

package com.example.inventory.repository;

import com.example.inventory.dto.report.ProductStockValue;
import com.example.inventory.entity.StockItem;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link StockItem}, including the <b>pessimistic lock</b> used by stock movements.
 */
public interface StockItemRepository extends JpaRepository<StockItem, Long>, StockItemRepositoryCustom {

    /**
     * <b>Pessimistic write lock</b>: {@code SELECT ... FOR UPDATE}. The row stays locked until the
     * surrounding transaction commits or rolls back, so two concurrent "issue 5 units" requests are
     * serialised and stock can never go negative. The lock-timeout hint makes a blocked request fail after
     * 3 seconds ({@code PessimisticLockingFailureException}, HTTP 409) instead of hanging.
     *
     * <p>Must be called inside a {@code @Transactional} method, otherwise the lock is released at once.</p>
     *
     * @param productId   product id
     * @param warehouseId warehouse id
     * @return the locked stock row, if it exists
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select si from StockItem si where si.product.id = :productId and si.warehouse.id = :warehouseId")
    Optional<StockItem> findForUpdate(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

    /**
     * Derived query without locking.
     *
     * @param productId   product id
     * @param warehouseId warehouse id
     * @return the stock row, if it exists
     */
    Optional<StockItem> findByProductIdAndWarehouseId(Long productId, Long warehouseId);

    /**
     * Loads one stock item with its product and warehouse ({@code @EntityGraph} = fetch join).
     *
     * @param id stock item id
     * @return the stock item, if any
     */
    @EntityGraph(attributePaths = {"product", "warehouse"})
    Optional<StockItem> findWithDetailsById(Long id);

    /**
     * Derived query with an {@code @EntityGraph}: all stock rows of a product.
     *
     * @param productId product id
     * @return stock rows
     */
    @EntityGraph(attributePaths = {"product", "warehouse"})
    List<StockItem> findByProductIdOrderByWarehouseCodeAsc(Long productId);

    /**
     * @param productId product id
     * @param quantity  threshold
     * @return {@code true} if the product has more than {@code quantity} units in some warehouse
     */
    boolean existsByProductIdAndQuantityGreaterThan(Long productId, int quantity);

    /**
     * @param warehouseId warehouse id
     * @return {@code true} if any stock row references the warehouse
     */
    boolean existsByWarehouseId(Long warehouseId);

    /**
     * JPQL aggregate with {@code coalesce}, used for the warehouse-capacity check.
     *
     * @param warehouseId warehouse id
     * @return total units in the warehouse (0 if empty)
     */
    @Query("select coalesce(sum(si.quantity), 0) from StockItem si where si.warehouse.id = :warehouseId")
    long totalUnitsInWarehouse(@Param("warehouseId") Long warehouseId);

    /**
     * <b>JPQL constructor expression</b> ({@code select new ...}) with {@code group by} and a
     * {@link Pageable} used only as a LIMIT.
     *
     * @param pageable e.g. {@code PageRequest.of(0, 5)} for the top five
     * @return products ordered by stock value, highest first
     */
    @Query("""
            select new com.example.inventory.dto.report.ProductStockValue(
                       p.id, p.sku, p.name, sum(si.quantity), sum(si.quantity * p.unitPrice))
              from StockItem si join si.product p
             group by p.id, p.sku, p.name
             order by sum(si.quantity * p.unitPrice) desc, p.sku
            """)
    List<ProductStockValue> topByStockValue(Pageable pageable);
}

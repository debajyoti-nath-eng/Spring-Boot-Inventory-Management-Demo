package com.example.inventory.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.inventory.config.JpaConfig;
import com.example.inventory.dto.StockMovementFilter;
import com.example.inventory.dto.report.ProductStockValue;
import com.example.inventory.dto.report.WarehouseValuation;
import com.example.inventory.entity.MovementType;
import com.example.inventory.entity.StockItem;
import com.example.inventory.entity.StockMovement;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * Repository slice test of {@link StockItemRepository}, {@link StockMovementRepository} and their Criteria
 * API fragments: fetch-join search, DTO projections, JPQL constructor expression, native query,
 * Specifications, {@code CriteriaDelete} and optimistic locking.
 */
@DataJpaTest
@Import(JpaConfig.class)
class StockRepositoryTest {

    @Autowired
    private StockItemRepository stock;
    @Autowired
    private StockMovementRepository movements;
    @Autowired
    private EntityManager em;

    @Test
    void searchFiltersAndSortsByWarehouseThenSku() {
        List<StockItem> north = stock.search(null, 1L, null, null);
        assertThat(north).extracting(s -> s.getProduct().getSku())
                .containsExactly("ELE-1001", "ELE-1002", "FUR-3001", "OFF-2001");

        assertThat(stock.search(1L, null, 100, null)).extracting(s -> s.getWarehouse().getCode())
                .containsExactly("WH-NORTH");
        assertThat(stock.search(null, null, null, true)).extracting(s -> s.getProduct().getSku())
                .containsExactly("ELE-1002", "ELE-1001", "ELE-1003", "OFF-2002", "FUR-3002");
    }

    @Test
    void valuationByWarehouseIsAConstructedDto() {
        List<WarehouseValuation> rows = stock.valuationByWarehouse();

        assertThat(rows).extracting(WarehouseValuation::warehouseCode).containsExactly("WH-NORTH", "WH-SOUTH", "WH-WEST");
        WarehouseValuation west = rows.get(2);
        assertThat(west.itemCount()).isEqualTo(2);
        assertThat(west.totalUnits()).isEqualTo(302);
        assertThat(west.totalValue()).isEqualByComparingTo("2645.00");   // 300 * 5.49 + 2 * 499.00
    }

    @Test
    void topByStockValueUsesJpqlConstructorExpressionAndLimit() {
        List<ProductStockValue> top = stock.topByStockValue(PageRequest.of(0, 2));

        assertThat(top).extracting(ProductStockValue::sku).containsExactly("OFF-2001", "ELE-1001");
        assertThat(top.get(0).stockValue()).isEqualByComparingTo("4392.00");
    }

    @Test
    void aggregatesAndExistenceChecks() {
        assertThat(stock.totalUnitsInWarehouse(2L)).isEqualTo(115);
        assertThat(stock.totalUnitsInWarehouse(999L)).isZero();
        assertThat(stock.existsByProductIdAndQuantityGreaterThan(1L, 0)).isTrue();
        assertThat(stock.existsByWarehouseId(3L)).isTrue();
        assertThat(stock.findByProductIdOrderByWarehouseCodeAsc(1L)).hasSize(2);
    }

    @Test
    void findForUpdateReturnsTheLockedRow() {
        // In a single transaction we can only show that the locking query runs (SELECT ... FOR UPDATE);
        // the concurrent behaviour is covered by InventoryApiIT.
        assertThat(stock.findForUpdate(1L, 1L)).get().extracting(StockItem::getQuantity).isEqualTo(120);
        assertThat(stock.findForUpdate(6L, 1L)).isEmpty();
    }

    @Test
    void staleVersionIsRejectedByOptimisticLocking() {
        StockItem stale = stock.findById(1L).orElseThrow();
        em.detach(stale);   // the "client" keeps version 0

        StockItem fresh = stock.findById(1L).orElseThrow();
        fresh.setQuantity(119);
        stock.saveAndFlush(fresh);   // someone else updates: version 0 -> 1

        stale.setQuantity(10);
        assertThatThrownBy(() -> stock.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void specificationsFilterMovements() {
        Page<StockMovement> all = movements.findAll(
                StockMovementSpecifications.matching(new StockMovementFilter(null, null, null, null, null)),
                PageRequest.of(0, 5, Sort.by("id")));
        assertThat(all.getTotalElements()).isEqualTo(9);

        Page<StockMovement> wh1In = movements.findAll(StockMovementSpecifications.matching(
                        new StockMovementFilter(null, 1L, MovementType.IN, Instant.now().minus(Duration.ofDays(1)),
                                Instant.now().plus(Duration.ofDays(1)))),
                PageRequest.of(0, 10));
        assertThat(wh1In.getContent()).extracting(m -> m.getToWarehouse().getId()).containsOnly(1L).hasSize(4);

        assertThat(movements.findAll(StockMovementSpecifications.forProduct(1L), PageRequest.of(0, 10)))
                .hasSize(2);
        assertThat(movements.findAll(StockMovementSpecifications.ofType(MovementType.OUT), PageRequest.of(0, 10)))
                .isEmpty();
    }

    @Test
    void nativeQueryProjectsMovementTotals() {
        List<StockMovementRepository.MovementTotals> totals =
                movements.movementTotals(Instant.now().minus(Duration.ofDays(1)), Instant.now().plus(Duration.ofDays(1)));

        assertThat(totals).hasSize(1);
        assertThat(totals.get(0).getType()).isEqualTo("IN");
        assertThat(totals.get(0).getMovementCount()).isEqualTo(9);
        assertThat(totals.get(0).getTotalQuantity()).isEqualTo(1074);
    }

    @Test
    void criteriaDeletePurgesOldMovements() {
        StockMovement old = movements.findById(1L).orElseThrow();
        old.setOccurredAt(Instant.parse("2020-01-01T00:00:00Z"));
        movements.saveAndFlush(old);

        assertThat(movements.purgeOlderThan(Instant.parse("2021-01-01T00:00:00Z"))).isEqualTo(1);
        em.clear();
        assertThat(movements.count()).isEqualTo(8);
        assertThat(movements.existsByProductId(1L)).isTrue();
        assertThat(movements.findWithProductById(2L)).get().extracting(m -> m.getProduct().getSku()).isEqualTo("ELE-1001");
    }
}

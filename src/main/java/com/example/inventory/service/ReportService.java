package com.example.inventory.service;

import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.report.CategorySummary;
import com.example.inventory.dto.report.LowStockProduct;
import com.example.inventory.dto.report.MovementSummary;
import com.example.inventory.dto.report.ProductStockValue;
import com.example.inventory.dto.report.WarehouseValuation;
import com.example.inventory.exception.InvalidRequestException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.StockMovementRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only reports. Each one shows a different query technique; see the repository method it calls.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private final ProductRepository products;
    private final StockItemRepository stock;
    private final StockMovementRepository movements;

    /**
     * @param products  product repository
     * @param stock     stock item repository
     * @param movements stock movement repository
     */
    public ReportService(ProductRepository products, StockItemRepository stock, StockMovementRepository movements) {
        this.products = products;
        this.stock = stock;
        this.movements = movements;
    }

    /** @return stock units and value per warehouse (Criteria API, {@code cb.construct}, SUM of a product) */
    public List<WarehouseValuation> stockValuation() {
        return stock.valuationByWarehouse();
    }

    /**
     * @param minProducts only categories with at least this many products
     * @return per-category statistics (Criteria API, Tuple, GROUP BY, HAVING)
     */
    public List<CategorySummary> categorySummary(long minProducts) {
        return products.categorySummary(minProducts);
    }

    /** @return ACTIVE products below their re-order level (Criteria API, LEFT JOIN, HAVING) */
    public List<LowStockProduct> lowStock() {
        return products.findLowStock();
    }

    /** @return products without any stock (Criteria API, NOT EXISTS subquery) */
    public List<ProductResponse> withoutStock() {
        return products.findWithoutStock().stream().map(InventoryMapper::toListItem).toList();
    }

    /**
     * @param limit how many products (1-50)
     * @return products with the highest stock value (JPQL constructor expression)
     */
    public List<ProductStockValue> topByStockValue(int limit) {
        return stock.topByStockValue(PageRequest.of(0, limit));
    }

    /**
     * @param from inclusive start
     * @param to   exclusive end
     * @return movement counts and units per type (native SQL, interface projection)
     */
    public List<MovementSummary> movementSummary(Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new InvalidRequestException("'from' must be before 'to'");
        }
        return movements.movementTotals(from, to).stream()
                .map(t -> new MovementSummary(t.getType(), t.getMovementCount(), t.getTotalQuantity()))
                .toList();
    }
}

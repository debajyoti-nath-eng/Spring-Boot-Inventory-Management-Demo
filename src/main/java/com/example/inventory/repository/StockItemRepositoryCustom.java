package com.example.inventory.repository;

import com.example.inventory.dto.report.WarehouseValuation;
import com.example.inventory.entity.StockItem;
import java.util.List;

/**
 * Stock-item queries written with the Criteria API (implemented by {@link StockItemRepositoryImpl}).
 */
public interface StockItemRepositoryCustom {

    /**
     * Dynamic search with two fetch joins.
     *
     * @param productId    optional product filter
     * @param warehouseId  optional warehouse filter
     * @param minQuantity  optional minimum quantity (inclusive)
     * @param belowReorder {@code true}: only rows whose quantity is below the product's re-order level
     * @return matching rows ordered by warehouse code, then SKU
     */
    List<StockItem> search(Long productId, Long warehouseId, Integer minQuantity, Boolean belowReorder);

    /**
     * Stock value per warehouse: {@code SUM(si.quantity * p.unitPrice)} grouped by warehouse, as DTOs.
     *
     * @return one row per warehouse that holds stock, ordered by code
     */
    List<WarehouseValuation> valuationByWarehouse();
}

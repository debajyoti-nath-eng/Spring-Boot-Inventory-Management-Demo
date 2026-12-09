package com.example.inventory.dto.report;

import java.math.BigDecimal;

/**
 * Stock value of one warehouse: {@code SUM(quantity)} and {@code SUM(quantity * unitPrice)}.
 *
 * <p><b>Criteria API feature: DTO projection with {@code cb.construct(...)}.</b> Hibernate calls this
 * constructor once per result row, so no entity is loaded or managed. The parameter types must match the
 * selected expressions exactly (SUM of an int is a {@code Long}).</p>
 *
 * @param warehouseId   warehouse id
 * @param warehouseCode warehouse code
 * @param itemCount     number of stock rows (products) in the warehouse
 * @param totalUnits    total units
 * @param totalValue    total value at unit price
 */
public record WarehouseValuation(Long warehouseId, String warehouseCode, Long itemCount, Long totalUnits,
                                 BigDecimal totalValue) {
}

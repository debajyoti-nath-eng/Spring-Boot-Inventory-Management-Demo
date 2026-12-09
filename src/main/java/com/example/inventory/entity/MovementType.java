package com.example.inventory.entity;

/**
 * Kind of {@link StockMovement}.
 */
public enum MovementType {
    /** Goods received into a warehouse (purchase order, return). Only {@code toWarehouse} is set. */
    IN,
    /** Goods issued from a warehouse (sales order, scrap). Only {@code fromWarehouse} is set. */
    OUT,
    /** Goods moved between two warehouses. Both warehouses are set. */
    TRANSFER,
    /** Manual correction after a stock count. The quantity is the signed difference. */
    ADJUSTMENT
}

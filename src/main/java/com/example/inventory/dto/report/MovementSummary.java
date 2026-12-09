package com.example.inventory.dto.report;

/**
 * Number of movements and units per movement type. Produced by a <b>native SQL</b> query mapped to the
 * interface projection {@code StockMovementRepository.MovementTotals}.
 *
 * @param type          movement type name
 * @param movementCount number of movements
 * @param totalQuantity sum of quantities
 */
public record MovementSummary(String type, long movementCount, long totalQuantity) {
}

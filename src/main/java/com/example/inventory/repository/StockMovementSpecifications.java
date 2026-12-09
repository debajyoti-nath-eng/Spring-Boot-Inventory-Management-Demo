package com.example.inventory.repository;

import com.example.inventory.dto.StockMovementFilter;
import com.example.inventory.entity.MovementType;
import com.example.inventory.entity.StockMovement;
import java.time.Instant;
import org.springframework.data.jpa.domain.Specification;

/**
 * Reusable <b>Spring Data JPA {@link Specification}s</b> for {@link StockMovement}.
 *
 * <p>A Specification is a small lambda {@code (root, query, cb) -> Predicate}: a piece of Criteria API code
 * with a name. Each one returns {@code null} when its parameter is {@code null}, which Spring Data treats as
 * "no restriction", so they can be combined freely with {@link Specification#allOf}.</p>
 */
public final class StockMovementSpecifications {

    private StockMovementSpecifications() {
    }

    /**
     * Combines all filters with AND.
     *
     * @param f filter, every field optional
     * @return the combined specification
     */
    public static Specification<StockMovement> matching(StockMovementFilter f) {
        return Specification.allOf(
                forProduct(f.productId()),
                touchesWarehouse(f.warehouseId()),
                ofType(f.type()),
                occurredFrom(f.from()),
                occurredBefore(f.to()));
    }

    /**
     * @param productId product id or {@code null}
     * @return {@code m.product.id = ?}
     */
    public static Specification<StockMovement> forProduct(Long productId) {
        return (root, query, cb) -> productId == null ? null : cb.equal(root.get("product").get("id"), productId);
    }

    /**
     * An OR of two paths: the movement went out of <em>or</em> into the warehouse.
     *
     * @param warehouseId warehouse id or {@code null}
     * @return {@code m.fromWarehouse.id = ? OR m.toWarehouse.id = ?}
     */
    public static Specification<StockMovement> touchesWarehouse(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null ? null : cb.or(
                cb.equal(root.get("fromWarehouse").get("id"), warehouseId),
                cb.equal(root.get("toWarehouse").get("id"), warehouseId));
    }

    /**
     * @param type movement type or {@code null}
     * @return {@code m.type = ?}
     */
    public static Specification<StockMovement> ofType(MovementType type) {
        return (root, query, cb) -> type == null ? null : cb.equal(root.get("type"), type);
    }

    /**
     * @param from inclusive start or {@code null}
     * @return {@code m.occurredAt >= ?}
     */
    public static Specification<StockMovement> occurredFrom(Instant from) {
        return (root, query, cb) -> from == null ? null : cb.greaterThanOrEqualTo(root.get("occurredAt"), from);
    }

    /**
     * @param to exclusive end or {@code null}
     * @return {@code m.occurredAt < ?}
     */
    public static Specification<StockMovement> occurredBefore(Instant to) {
        return (root, query, cb) -> to == null ? null : cb.lessThan(root.get("occurredAt"), to);
    }
}

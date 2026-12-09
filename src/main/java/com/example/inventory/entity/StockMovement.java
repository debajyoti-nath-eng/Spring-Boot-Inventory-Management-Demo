package com.example.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One line of the stock journal. Every change of a {@link StockItem} quantity writes a movement, so the
 * current stock can always be explained (and audited) from the history.
 *
 * <p>Movements are never updated through the API; old ones can be purged in bulk with a
 * {@code CriteriaDelete} (see {@code StockMovementRepositoryImpl#purgeOlderThan}).</p>
 */
@Entity
@Table(name = "stock_movement")
public class StockMovement extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "stock_movement_seq")
    @SequenceGenerator(name = "stock_movement_seq", sequenceName = "stock_movement_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_warehouse_id")
    private Warehouse fromWarehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_warehouse_id")
    private Warehouse toWarehouse;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 20)
    private MovementType type;

    @Column(nullable = false)
    private int quantity;

    @Column(length = 100)
    private String reference;

    @Column(length = 500)
    private String note;

    @Column(name = "performed_by", length = 100)
    private String performedBy;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Required by JPA. */
    protected StockMovement() {
    }

    /**
     * @param product       the product moved
     * @param type          movement type
     * @param fromWarehouse source warehouse ({@code null} for IN)
     * @param toWarehouse   target warehouse ({@code null} for OUT)
     * @param quantity      units moved (signed difference for ADJUSTMENT)
     */
    public StockMovement(Product product, MovementType type, Warehouse fromWarehouse, Warehouse toWarehouse,
                         int quantity) {
        this.product = product;
        this.type = type;
        this.fromWarehouse = fromWarehouse;
        this.toWarehouse = toWarehouse;
        this.quantity = quantity;
        this.occurredAt = Instant.now();
    }

    /** @return database id */
    public Long getId() {
        return id;
    }

    /** @return the product (lazy proxy unless fetch-joined) */
    public Product getProduct() {
        return product;
    }

    /** @return source warehouse, {@code null} for IN */
    public Warehouse getFromWarehouse() {
        return fromWarehouse;
    }

    /** @return target warehouse, {@code null} for OUT */
    public Warehouse getToWarehouse() {
        return toWarehouse;
    }

    /** @return movement type */
    public MovementType getType() {
        return type;
    }

    /** @return units moved (signed for ADJUSTMENT) */
    public int getQuantity() {
        return quantity;
    }

    /** @return external reference such as a purchase-order number, may be {@code null} */
    public String getReference() {
        return reference;
    }

    /** @param reference external reference */
    public void setReference(String reference) {
        this.reference = reference;
    }

    /** @return free-text note, may be {@code null} */
    public String getNote() {
        return note;
    }

    /** @param note free-text note */
    public void setNote(String note) {
        this.note = note;
    }

    /** @return operator name supplied by the client (informational only, not authenticated) */
    public String getPerformedBy() {
        return performedBy;
    }

    /** @param performedBy operator name */
    public void setPerformedBy(String performedBy) {
        this.performedBy = performedBy;
    }

    /** @return when the movement happened */
    public Instant getOccurredAt() {
        return occurredAt;
    }

    /** @param occurredAt when the movement happened (tests and imports only) */
    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }
}

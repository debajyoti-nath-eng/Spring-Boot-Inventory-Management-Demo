package com.example.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Quantity on hand of one {@link Product} in one {@link Warehouse}: at most one row per pair
 * (unique constraint {@code uk_stock_product_warehouse}).
 *
 * <p>This is the row that concurrent requests fight over, so it shows both locking styles:</p>
 * <ul>
 *   <li><b>Pessimistic locking</b> for receive / issue / transfer: the row is read with
 *       {@code SELECT ... FOR UPDATE} ({@code @Lock(PESSIMISTIC_WRITE)} in {@code StockItemRepository}), so
 *       a second transaction waits until the first commits. Good for short, frequent, high-contention
 *       updates where retrying would be wasteful.</li>
 *   <li><b>Optimistic locking</b> for stock-count adjustments: the inherited {@code @Version} column is
 *       compared on UPDATE and the client must send it back in {@code If-Match}. Good for "read, think,
 *       then write" workflows where holding a database lock would be wrong.</li>
 * </ul>
 */
@Entity
@Table(name = "stock_item",
        uniqueConstraints = @UniqueConstraint(name = "uk_stock_product_warehouse",
                columnNames = {"product_id", "warehouse_id"}))
public class StockItem extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "stock_item_seq")
    @SequenceGenerator(name = "stock_item_seq", sequenceName = "stock_item_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(nullable = false)
    private int quantity;

    /** Required by JPA. */
    protected StockItem() {
    }

    /**
     * @param product   the product
     * @param warehouse the warehouse
     * @param quantity  initial quantity (0 or more)
     */
    public StockItem(Product product, Warehouse warehouse, int quantity) {
        this.product = product;
        this.warehouse = warehouse;
        this.quantity = quantity;
    }

    /** @return database id */
    public Long getId() {
        return id;
    }

    /** @return the product (lazy proxy unless fetch-joined) */
    public Product getProduct() {
        return product;
    }

    /** @return the warehouse (lazy proxy unless fetch-joined) */
    public Warehouse getWarehouse() {
        return warehouse;
    }

    /** @return units on hand */
    public int getQuantity() {
        return quantity;
    }

    /** @param quantity new units on hand (0 or more; the database CHECK constraint enforces it too) */
    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }
}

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A stock-keeping unit: something the business buys, stores and sells.
 *
 * <p>Relationships (the heart of this POC's JPA mapping):</p>
 * <ul>
 *   <li><b>{@code @ManyToOne(fetch = LAZY)} {@link Category}</b>: many products share one category; the
 *       {@code category_id} foreign key lives in this table, so Product is the owning side. LAZY means the
 *       category is loaded only when needed; queries that need it use a <em>fetch join</em> instead
 *       (see {@code ProductRepositoryImpl#findDetailedById}).</li>
 *   <li><b>{@code @ManyToMany} {@link Supplier}</b> through the join table {@code product_supplier}.
 *       This side declares {@code @JoinTable}, so it owns the relationship: use
 *       {@link #addSupplier(Supplier)} / {@link #removeSupplier(Supplier)}, which keep both sides in sync.</li>
 *   <li><b>{@code @OneToMany(mappedBy = "product")} {@link StockItem}</b>: the quantity per warehouse.</li>
 * </ul>
 */
@Entity
@Table(name = "product")
public class Product extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "product_seq")
    @SequenceGenerator(name = "product_seq", sequenceName = "product_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 20, unique = true)
    private String sku;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "reorder_level", nullable = false)
    private int reorderLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductStatus status = ProductStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToMany
    @JoinTable(name = "product_supplier",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "supplier_id"))
    private Set<Supplier> suppliers = new HashSet<>();

    @OneToMany(mappedBy = "product")
    private List<StockItem> stockItems = new ArrayList<>();

    /** Required by JPA. */
    protected Product() {
    }

    /**
     * @param sku          unique stock-keeping unit, e.g. {@code ELE-1001}
     * @param name         display name
     * @param unitPrice    price of one unit
     * @param reorderLevel total quantity below which the product should be re-ordered
     * @param category     owning category
     */
    public Product(String sku, String name, BigDecimal unitPrice, int reorderLevel, Category category) {
        this.sku = sku;
        this.name = name;
        this.unitPrice = unitPrice;
        this.reorderLevel = reorderLevel;
        this.category = category;
    }

    /**
     * Links a supplier, updating <em>both</em> sides of the bidirectional {@code @ManyToMany} so the
     * in-memory object graph matches what will be written to {@code product_supplier}.
     *
     * @param supplier supplier to link
     */
    public void addSupplier(Supplier supplier) {
        suppliers.add(supplier);
        supplier.getProducts().add(this);
    }

    /**
     * Unlinks a supplier from both sides of the relationship.
     *
     * @param supplier supplier to unlink
     */
    public void removeSupplier(Supplier supplier) {
        suppliers.remove(supplier);
        supplier.getProducts().remove(this);
    }

    /** @return database id */
    public Long getId() {
        return id;
    }

    /** @return unique SKU */
    public String getSku() {
        return sku;
    }

    /** @param sku new unique SKU */
    public void setSku(String sku) {
        this.sku = sku;
    }

    /** @return display name */
    public String getName() {
        return name;
    }

    /** @param name new display name */
    public void setName(String name) {
        this.name = name;
    }

    /** @return description, may be {@code null} */
    public String getDescription() {
        return description;
    }

    /** @param description new description */
    public void setDescription(String description) {
        this.description = description;
    }

    /** @return price of one unit */
    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    /** @param unitPrice new unit price */
    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    /** @return re-order threshold (total units over all warehouses) */
    public int getReorderLevel() {
        return reorderLevel;
    }

    /** @param reorderLevel new re-order threshold */
    public void setReorderLevel(int reorderLevel) {
        this.reorderLevel = reorderLevel;
    }

    /** @return life-cycle status */
    public ProductStatus getStatus() {
        return status;
    }

    /** @param status new life-cycle status */
    public void setStatus(ProductStatus status) {
        this.status = status;
    }

    /** @return the category (lazy proxy unless fetch-joined) */
    public Category getCategory() {
        return category;
    }

    /** @param category new category */
    public void setCategory(Category category) {
        this.category = category;
    }

    /** @return linked suppliers (owning side of the many-to-many) */
    public Set<Supplier> getSuppliers() {
        return suppliers;
    }

    /** @return stock rows per warehouse (lazy, inverse side) */
    public List<StockItem> getStockItems() {
        return stockItems;
    }
}

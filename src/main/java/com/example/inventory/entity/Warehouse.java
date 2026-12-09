package com.example.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/**
 * A physical storage location. {@code capacity} is the maximum total number of units it can hold.
 *
 * <p><b>JPA feature: {@code @OneToMany(mappedBy = "warehouse")}</b> to its {@link StockItem}s.</p>
 */
@Entity
@Table(name = "warehouse")
public class Warehouse extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "warehouse_seq")
    @SequenceGenerator(name = "warehouse_seq", sequenceName = "warehouse_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 20, unique = true)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "warehouse")
    private List<StockItem> stockItems = new ArrayList<>();

    /** Required by JPA. */
    protected Warehouse() {
    }

    /**
     * @param code     unique business code, e.g. {@code WH-NORTH}
     * @param name     display name
     * @param city     city
     * @param capacity maximum total units
     */
    public Warehouse(String code, String name, String city, int capacity) {
        this.code = code;
        this.name = name;
        this.city = city;
        this.capacity = capacity;
    }

    /** @return database id */
    public Long getId() {
        return id;
    }

    /** @return unique business code */
    public String getCode() {
        return code;
    }

    /** @param code new unique code */
    public void setCode(String code) {
        this.code = code;
    }

    /** @return display name */
    public String getName() {
        return name;
    }

    /** @param name new display name */
    public void setName(String name) {
        this.name = name;
    }

    /** @return city */
    public String getCity() {
        return city;
    }

    /** @param city new city */
    public void setCity(String city) {
        this.city = city;
    }

    /** @return maximum total units */
    public int getCapacity() {
        return capacity;
    }

    /** @param capacity new maximum total units */
    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    /** @return {@code true} if stock may be moved into or out of this warehouse */
    public boolean isActive() {
        return active;
    }

    /** @param active new active flag */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** @return stock rows of this warehouse (lazy, inverse side) */
    public List<StockItem> getStockItems() {
        return stockItems;
    }
}

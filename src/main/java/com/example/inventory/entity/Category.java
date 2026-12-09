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
 * A product category, e.g. "Electronics".
 *
 * <p><b>JPA feature: {@code @OneToMany(mappedBy = "category")}.</b> One category has many products. The
 * foreign key column ({@code product.category_id}) belongs to {@link Product}, which is therefore the
 * <em>owning</em> side; this list is the read-only <em>inverse</em> side and is loaded lazily (only when
 * accessed inside a transaction).</p>
 *
 * <p><b>JPA feature: {@code @SequenceGenerator}.</b> Ids come from the database sequence
 * {@code category_seq}; {@code allocationSize = 50} lets Hibernate reserve 50 ids per round trip.</p>
 */
@Entity
@Table(name = "category")
public class Category extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "category_seq")
    @SequenceGenerator(name = "category_seq", sequenceName = "category_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String name;

    @Column(length = 500)
    private String description;

    @OneToMany(mappedBy = "category")
    private List<Product> products = new ArrayList<>();

    /** Required by JPA. */
    protected Category() {
    }

    /**
     * @param name        unique category name
     * @param description optional description
     */
    public Category(String name, String description) {
        this.name = name;
        this.description = description;
    }

    /** @return database id */
    public Long getId() {
        return id;
    }

    /** @return unique name */
    public String getName() {
        return name;
    }

    /** @param name new unique name */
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

    /** @return products of this category (lazy, inverse side) */
    public List<Product> getProducts() {
        return products;
    }
}

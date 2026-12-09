package com.example.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/**
 * A company that supplies products.
 *
 * <p><b>JPA feature: {@code @ManyToMany(mappedBy = "suppliers")}.</b> A supplier delivers many products and
 * a product can be bought from many suppliers. The join table {@code product_supplier} is declared on
 * {@link Product#getSuppliers()} (the owning side); this set is the inverse side, so changing it alone
 * does not change the database: always add/remove through the product.</p>
 */
@Entity
@Table(name = "supplier")
public class Supplier extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "supplier_seq")
    @SequenceGenerator(name = "supplier_seq", sequenceName = "supplier_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 20, unique = true)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 150)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToMany(mappedBy = "suppliers")
    private Set<Product> products = new HashSet<>();

    /** Required by JPA. */
    protected Supplier() {
    }

    /**
     * @param code  unique business code, e.g. {@code SUP-ACME}
     * @param name  display name
     * @param email contact e-mail, may be {@code null}
     * @param phone contact phone, may be {@code null}
     */
    public Supplier(String code, String name, String email, String phone) {
        this.code = code;
        this.name = name;
        this.email = email;
        this.phone = phone;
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

    /** @return contact e-mail, may be {@code null} */
    public String getEmail() {
        return email;
    }

    /** @param email new contact e-mail */
    public void setEmail(String email) {
        this.email = email;
    }

    /** @return contact phone, may be {@code null} */
    public String getPhone() {
        return phone;
    }

    /** @param phone new contact phone */
    public void setPhone(String phone) {
        this.phone = phone;
    }

    /** @return {@code true} if orders may be placed with this supplier */
    public boolean isActive() {
        return active;
    }

    /** @param active new active flag */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** @return products this supplier delivers (lazy, inverse side) */
    public Set<Product> getProducts() {
        return products;
    }
}

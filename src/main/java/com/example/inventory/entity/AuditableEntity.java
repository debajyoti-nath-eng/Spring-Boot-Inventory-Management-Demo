package com.example.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Common base class for every entity: auditing columns and an optimistic-locking version.
 *
 * <p><b>JPA feature: {@code @MappedSuperclass}.</b> The fields below become columns of each subclass's
 * own table; there is no table for this class.</p>
 *
 * <p><b>Spring Data JPA feature: auditing.</b> {@link AuditingEntityListener} fills
 * {@code @CreatedDate}, {@code @LastModifiedDate}, {@code @CreatedBy} and {@code @LastModifiedBy}
 * automatically on insert and update. It is switched on by {@code @EnableJpaAuditing} in
 * {@link com.example.inventory.config.JpaConfig}, and the "who" comes from the {@code AuditorAware}
 * bean defined there.</p>
 *
 * <p><b>JPA feature: {@code @Version} optimistic locking.</b> Hibernate adds
 * {@code WHERE version = ?} to every UPDATE/DELETE and increments the number. If another transaction
 * changed the row first, no row matches and Spring throws
 * {@code ObjectOptimisticLockingFailureException}, which the API turns into HTTP 409. The same number is
 * exposed to clients as the HTTP {@code ETag}.</p>
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditableEntity {

    @Version
    @Column(nullable = false)
    private Long version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", length = 100, updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "last_modified_by", length = 100)
    private String lastModifiedBy;

    /** @return optimistic-locking version, incremented by Hibernate on every update */
    public Long getVersion() {
        return version;
    }

    /**
     * Sets the version. Only tests and mappers of detached objects need this; Hibernate manages it otherwise.
     *
     * @param version the version number
     */
    public void setVersion(Long version) {
        this.version = version;
    }

    /** @return when the row was inserted (filled by auditing) */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** @return when the row was last updated (filled by auditing) */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** @return who inserted the row (filled by auditing from {@code AuditorAware}) */
    public String getCreatedBy() {
        return createdBy;
    }

    /** @return who last updated the row (filled by auditing from {@code AuditorAware}) */
    public String getLastModifiedBy() {
        return lastModifiedBy;
    }
}

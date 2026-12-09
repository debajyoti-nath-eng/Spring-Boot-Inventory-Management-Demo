package com.example.inventory.entity;

/**
 * Life-cycle state of a {@link Product}. Stored as text ({@code @Enumerated(EnumType.STRING)}), never as the
 * ordinal, so adding a constant later cannot silently change the meaning of existing rows.
 */
public enum ProductStatus {
    /** Can be received, issued and transferred. */
    ACTIVE,
    /** No longer sold; existing stock can still be issued, but no new stock is received. */
    DISCONTINUED
}

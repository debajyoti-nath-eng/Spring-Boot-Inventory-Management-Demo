package com.example.inventory.dto;

/**
 * A supplier as returned by the API.
 *
 * @param id      database id
 * @param code    unique code
 * @param name    display name
 * @param email   contact e-mail
 * @param phone   contact phone
 * @param active  whether orders may be placed
 * @param version optimistic-locking version
 */
public record SupplierResponse(Long id, String code, String name, String email, String phone, boolean active,
                               Long version) {
}

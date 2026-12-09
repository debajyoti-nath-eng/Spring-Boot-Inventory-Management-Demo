package com.example.inventory.dto;

/**
 * A warehouse as returned by the API.
 *
 * @param id       database id
 * @param code     unique code
 * @param name     display name
 * @param city     city
 * @param capacity maximum total units
 * @param active   whether stock may move in or out
 * @param version  optimistic-locking version
 */
public record WarehouseResponse(Long id, String code, String name, String city, int capacity, boolean active,
                                Long version) {
}

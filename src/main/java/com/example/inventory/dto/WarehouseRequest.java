package com.example.inventory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /warehouses} and {@code PUT /warehouses/{id}}.
 *
 * @param code     unique code, {@code WH-} followed by 2-17 upper-case letters or digits
 * @param name     display name
 * @param city     city
 * @param capacity maximum total units, greater than 0
 * @param active   optional; {@code true} when omitted
 */
public record WarehouseRequest(
        @NotBlank @Pattern(regexp = "^WH-[A-Z0-9]{2,17}$", message = "must look like WH-NORTH") String code,
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 100) String city,
        @NotNull @Positive Integer capacity,
        Boolean active) {
}

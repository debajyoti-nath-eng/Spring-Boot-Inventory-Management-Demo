package com.example.inventory.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /suppliers} and {@code PUT /suppliers/{id}} (full replacement).
 *
 * @param code   unique code, {@code SUP-} followed by 2-16 upper-case letters or digits
 * @param name   display name
 * @param email  optional contact e-mail
 * @param phone  optional phone number (digits, spaces, {@code + - ( )})
 * @param active optional; {@code true} when omitted
 */
public record SupplierRequest(
        @NotBlank @Pattern(regexp = "^SUP-[A-Z0-9]{2,16}$", message = "must look like SUP-ACME") String code,
        @NotBlank @Size(max = 150) String name,
        @Email @Size(max = 150) String email,
        @Pattern(regexp = "^[0-9+()\\- ]{5,30}$", message = "must be a phone number") String phone,
        Boolean active) {
}

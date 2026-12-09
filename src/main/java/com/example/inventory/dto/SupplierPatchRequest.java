package com.example.inventory.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /suppliers/{id}}: a <b>partial update</b>. Only the fields present (non-null) are
 * changed; the others keep their current value. Constraints are checked only on present fields, because
 * Bean Validation treats {@code null} as valid for every constraint except {@code @NotNull}.
 *
 * @param name   new display name
 * @param email  new e-mail
 * @param phone  new phone number
 * @param active new active flag
 */
public record SupplierPatchRequest(
        @Size(min = 1, max = 150) String name,
        @Email @Size(max = 150) String email,
        @Pattern(regexp = "^[0-9+()\\- ]{5,30}$", message = "must be a phone number") String phone,
        Boolean active) {
}

package com.example.inventory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /categories} and {@code PUT /categories/{id}}.
 *
 * <p><b>Bean Validation:</b> the annotations are checked when the controller parameter is marked
 * {@code @Valid}; a violation becomes HTTP 400 with one entry per field.</p>
 *
 * @param name        unique name, 1-100 characters
 * @param description optional, at most 500 characters
 */
public record CategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description) {
}

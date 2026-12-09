package com.example.inventory.dto;

import java.time.Instant;

/**
 * A category as returned by the API.
 *
 * @param id           database id
 * @param name         unique name
 * @param description  description
 * @param productCount number of products in the category ({@code null} where not computed)
 * @param version      optimistic-locking version (also sent as {@code ETag})
 * @param createdAt    creation time (auditing)
 * @param updatedAt    last update time (auditing)
 */
public record CategoryResponse(Long id, String name, String description, Long productCount, Long version,
                               Instant createdAt, Instant updatedAt) {
}

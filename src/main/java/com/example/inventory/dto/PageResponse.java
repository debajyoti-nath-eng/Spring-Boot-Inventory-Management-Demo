package com.example.inventory.dto;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * A stable JSON shape for paged results (Spring's {@code PageImpl} JSON is not a public contract).
 *
 * @param content       items of this page
 * @param page          zero-based page number
 * @param size          requested page size
 * @param totalElements total number of matching items (from the count query)
 * @param totalPages    total number of pages
 * @param first         whether this is the first page
 * @param last          whether this is the last page
 * @param <T>           item type
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages,
                              boolean first, boolean last) {

    /**
     * Converts a Spring Data page, mapping each element.
     *
     * @param page   the page
     * @param mapper element mapper, e.g. entity to DTO
     * @param <E>    source element type
     * @param <T>    target element type
     * @return the response
     */
    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }
}

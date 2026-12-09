package com.example.inventory.controller;

import com.example.inventory.dto.BulkOperationResponse;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.StockMovementFilter;
import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.entity.MovementType;
import com.example.inventory.service.InventoryService;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/stock-movements}: the read-only stock journal, filtered with Specifications, plus a bulk
 * purge of old entries.
 */
@RestController
@RequestMapping(path = ApiPaths.STOCK_MOVEMENTS, produces = MediaType.APPLICATION_JSON_VALUE)
public class StockMovementController {

    private final InventoryService service;

    /** @param service inventory service */
    public StockMovementController(InventoryService service) {
        this.service = service;
    }

    /**
     * {@code GET /stock-movements?productId=1&type=IN&from=2026-01-01T00:00:00Z&sort=occurredAt,desc}
     *
     * <p>{@code @DateTimeFormat(iso = DATE_TIME)} parses ISO-8601 instants such as
     * {@code 2026-12-01T00:00:00Z}.</p>
     *
     * @param productId   optional product
     * @param warehouseId optional warehouse (source or target)
     * @param type        optional movement type
     * @param from        optional inclusive start
     * @param to          optional exclusive end
     * @param pageable    paging and sorting (newest first by default)
     * @return one page of movements
     */
    @GetMapping
    public PageResponse<StockMovementResponse> list(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) MovementType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.movements(new StockMovementFilter(productId, warehouseId, type, from, to), pageable);
    }

    /**
     * @param id movement id
     * @return the movement
     */
    @GetMapping("/{id}")
    public StockMovementResponse get(@PathVariable Long id) {
        return service.movement(id);
    }

    /**
     * {@code DELETE /stock-movements?before=2025-01-01T00:00:00Z}: bulk purge (Criteria {@code CriteriaDelete}).
     * Returns 200 with a count rather than 204, because the caller needs to know how many rows went.
     *
     * @param before exclusive cutoff (required, not in the future)
     * @return number of movements deleted
     */
    @DeleteMapping
    public BulkOperationResponse purge(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant before) {
        return new BulkOperationResponse("purge-movements", service.purgeMovements(before));
    }
}

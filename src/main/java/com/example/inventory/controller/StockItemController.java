package com.example.inventory.controller;

import com.example.inventory.dto.StockAdjustmentRequest;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.service.InventoryService;
import com.example.inventory.util.ETags;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/stock-items}: current stock levels and the optimistic-locking stock-count adjustment.
 */
@RestController
@RequestMapping(path = ApiPaths.STOCK_ITEMS, produces = MediaType.APPLICATION_JSON_VALUE)
public class StockItemController {

    private final InventoryService service;

    /** @param service inventory service */
    public StockItemController(InventoryService service) {
        this.service = service;
    }

    /**
     * {@code GET /stock-items?productId=1&warehouseId=2&minQuantity=10&belowReorder=true}
     *
     * @param productId    optional product filter
     * @param warehouseId  optional warehouse filter
     * @param minQuantity  optional minimum quantity
     * @param belowReorder only rows below the product's re-order level
     * @return matching stock rows
     */
    @GetMapping
    public List<StockItemResponse> search(@RequestParam(required = false) Long productId,
                                          @RequestParam(required = false) Long warehouseId,
                                          @RequestParam(required = false) @PositiveOrZero Integer minQuantity,
                                          @RequestParam(defaultValue = "false") boolean belowReorder) {
        return service.searchStock(productId, warehouseId, minQuantity, belowReorder);
    }

    /**
     * @param id stock item id
     * @return 200 with ETag (needed for the adjustment)
     */
    @GetMapping("/{id}")
    public ResponseEntity<StockItemResponse> get(@PathVariable Long id) {
        StockItemResponse s = service.stockItem(id);
        return ResponseEntity.ok().eTag(ETags.of(s.version())).body(s);
    }

    /**
     * {@code PUT /stock-items/{id}/quantity}: set the counted quantity. <b>{@code If-Match} is required</b>
     * (428 if missing, 412 if stale).
     *
     * @param id       stock item id
     * @param ifMatch  ETag from a previous GET
     * @param operator optional {@code X-Operator}
     * @param request  counted quantity and reason
     * @return 200 with the updated item and its new ETag
     */
    @PutMapping(path = "/{id}/quantity", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<StockItemResponse> adjust(
            @PathVariable Long id,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @RequestHeader(name = ApiPaths.OPERATOR_HEADER, required = false) @Size(max = 100) String operator,
            @Valid @RequestBody StockAdjustmentRequest request) {
        StockItemResponse s = service.adjust(id, request, ifMatch, operator);
        return ResponseEntity.ok().eTag(ETags.of(s.version())).body(s);
    }
}

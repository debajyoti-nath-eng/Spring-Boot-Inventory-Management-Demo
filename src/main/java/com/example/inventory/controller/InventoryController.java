package com.example.inventory.controller;

import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.dto.StockReceiveRequest;
import com.example.inventory.dto.StockTransferRequest;
import com.example.inventory.service.InventoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * {@code /api/v1/inventory}: <b>business actions</b> (RPC-style resources) that change stock.
 *
 * <p>Each action creates a new stock-movement resource, so it is a {@code POST} answering
 * <b>201 Created</b> with the {@code Location} of that movement ({@code /api/v1/stock-movements/{id}}).</p>
 *
 * <p>The optional {@code X-Operator} request header ({@code @RequestHeader}) is stored on the movement as
 * information only. It is not authentication: anyone can send any value, so it is sanitised and never used
 * for auditing ({@code createdBy} comes from {@code AuditorAware}).</p>
 */
@RestController
@RequestMapping(path = ApiPaths.INVENTORY, produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = MediaType.APPLICATION_JSON_VALUE)
public class InventoryController {

    private final InventoryService service;

    /** @param service inventory service */
    public InventoryController(InventoryService service) {
        this.service = service;
    }

    /**
     * {@code POST /inventory/receipts}: goods in.
     *
     * @param operator optional {@code X-Operator} header
     * @param request  product, warehouse, quantity
     * @return 201 with the IN movement
     */
    @PostMapping("/receipts")
    public ResponseEntity<StockMovementResponse> receive(
            @RequestHeader(name = ApiPaths.OPERATOR_HEADER, required = false) @Size(max = 100) String operator,
            @Valid @RequestBody StockReceiveRequest request) {
        return created(service.receive(request, operator));
    }

    /**
     * {@code POST /inventory/receipts/batch}: several receipts, all or nothing.
     *
     * @param operator optional {@code X-Operator} header
     * @param requests receipts (1-100)
     * @return 201 with the IN movements
     */
    @PostMapping("/receipts/batch")
    @ResponseStatus(HttpStatus.CREATED)
    public List<StockMovementResponse> receiveBatch(
            @RequestHeader(name = ApiPaths.OPERATOR_HEADER, required = false) @Size(max = 100) String operator,
            @RequestBody @NotEmpty @Size(max = 100) List<@Valid StockReceiveRequest> requests) {
        return service.receiveAll(requests, operator);
    }

    /**
     * {@code POST /inventory/issues}: goods out; 409 when stock is insufficient.
     *
     * @param operator optional {@code X-Operator} header
     * @param request  product, warehouse, quantity
     * @return 201 with the OUT movement
     */
    @PostMapping("/issues")
    public ResponseEntity<StockMovementResponse> issue(
            @RequestHeader(name = ApiPaths.OPERATOR_HEADER, required = false) @Size(max = 100) String operator,
            @Valid @RequestBody StockReceiveRequest request) {
        return created(service.issue(request, operator));
    }

    /**
     * {@code POST /inventory/transfers}: move stock between warehouses.
     *
     * @param operator optional {@code X-Operator} header
     * @param request  product, source, target, quantity
     * @return 201 with the TRANSFER movement
     */
    @PostMapping("/transfers")
    public ResponseEntity<StockMovementResponse> transfer(
            @RequestHeader(name = ApiPaths.OPERATOR_HEADER, required = false) @Size(max = 100) String operator,
            @Valid @RequestBody StockTransferRequest request) {
        return created(service.transfer(request, operator));
    }

    private static ResponseEntity<StockMovementResponse> created(StockMovementResponse m) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.STOCK_MOVEMENTS + "/{id}").buildAndExpand(m.id()).toUri();
        return ResponseEntity.created(location).body(m);
    }
}

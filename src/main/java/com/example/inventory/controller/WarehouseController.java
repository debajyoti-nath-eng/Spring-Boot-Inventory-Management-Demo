package com.example.inventory.controller;

import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.WarehouseRequest;
import com.example.inventory.dto.WarehouseResponse;
import com.example.inventory.service.WarehouseService;
import com.example.inventory.util.ETags;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * {@code /api/v1/warehouses}: CRUD and the nested stock collection {@code /{id}/stock}.
 */
@RestController
@RequestMapping(path = ApiPaths.WAREHOUSES, produces = MediaType.APPLICATION_JSON_VALUE)
public class WarehouseController {

    private final WarehouseService service;

    /** @param service warehouse service */
    public WarehouseController(WarehouseService service) {
        this.service = service;
    }

    /**
     * @param city optional city filter
     * @return all warehouses (small, unpaged collection), ordered by code
     */
    @GetMapping
    public List<WarehouseResponse> list(@RequestParam(required = false) String city) {
        return service.list(city);
    }

    /**
     * @param id warehouse id
     * @return 200 with ETag
     */
    @GetMapping("/{id}")
    public ResponseEntity<WarehouseResponse> get(@PathVariable Long id) {
        WarehouseResponse w = service.get(id);
        return ResponseEntity.ok().eTag(ETags.of(w.version())).body(w);
    }

    /**
     * @param request new warehouse
     * @return 201 with Location and ETag
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WarehouseResponse> create(@Valid @RequestBody WarehouseRequest request) {
        WarehouseResponse w = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(w.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(w.version())).body(w);
    }

    /**
     * @param id      warehouse id
     * @param ifMatch optional {@code If-Match}
     * @param request new values
     * @return 200 with the new ETag
     */
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WarehouseResponse> update(@PathVariable Long id,
                                                    @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                    @Valid @RequestBody WarehouseRequest request) {
        WarehouseResponse w = service.update(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(w.version())).body(w);
    }

    /**
     * @param id warehouse id
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    /**
     * Nested resource {@code GET /warehouses/{id}/stock?minQuantity=10&belowReorder=true}.
     *
     * @param id           warehouse id
     * @param minQuantity  optional minimum quantity, 0 or more
     * @param belowReorder only rows below the product's re-order level
     * @return the warehouse's stock rows
     */
    @GetMapping("/{id}/stock")
    public List<StockItemResponse> stock(@PathVariable Long id,
                                         @RequestParam(required = false) @PositiveOrZero Integer minQuantity,
                                         @RequestParam(defaultValue = "false") boolean belowReorder) {
        return service.stock(id, minQuantity, belowReorder);
    }
}

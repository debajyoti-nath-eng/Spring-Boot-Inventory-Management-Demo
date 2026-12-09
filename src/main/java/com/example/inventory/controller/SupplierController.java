package com.example.inventory.controller;

import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.SupplierPatchRequest;
import com.example.inventory.dto.SupplierRequest;
import com.example.inventory.dto.SupplierResponse;
import com.example.inventory.service.SupplierService;
import com.example.inventory.util.ETags;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
 * {@code /api/v1/suppliers}: CRUD with both a full replacement ({@code PUT}) and a partial update
 * ({@code PATCH}), filtering with {@code @RequestParam}, and the nested collection {@code /{id}/products}.
 */
@RestController
@RequestMapping(path = ApiPaths.SUPPLIERS, produces = MediaType.APPLICATION_JSON_VALUE)
public class SupplierController {

    /** Media type of a JSON Merge Patch document (RFC 7396). */
    public static final String MERGE_PATCH_JSON = "application/merge-patch+json";

    private final SupplierService service;

    /** @param service supplier service */
    public SupplierController(SupplierService service) {
        this.service = service;
    }

    /**
     * {@code GET /suppliers?active=true&name=acme&page=0&size=20&sort=code}
     *
     * @param active   optional filter ({@code @RequestParam(required = false)})
     * @param name     optional name fragment, at most 100 characters (validated by method validation)
     * @param pageable paging and sorting
     * @return one page of suppliers
     */
    @GetMapping
    public PageResponse<SupplierResponse> list(@RequestParam(required = false) Boolean active,
                                               @RequestParam(required = false) @Size(max = 100) String name,
                                               @PageableDefault(size = 20, sort = "code") Pageable pageable) {
        return service.list(active, name, pageable);
    }

    /**
     * @param id supplier id
     * @return 200 with ETag
     */
    @GetMapping("/{id}")
    public ResponseEntity<SupplierResponse> get(@PathVariable Long id) {
        SupplierResponse s = service.get(id);
        return ResponseEntity.ok().eTag(ETags.of(s.version())).body(s);
    }

    /**
     * @param request new supplier
     * @return 201 with Location and ETag
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SupplierResponse> create(@Valid @RequestBody SupplierRequest request) {
        SupplierResponse s = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(s.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(s.version())).body(s);
    }

    /**
     * Full replacement.
     *
     * @param id      supplier id
     * @param ifMatch optional {@code If-Match}
     * @param request all fields
     * @return 200 with the new ETag
     */
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SupplierResponse> replace(@PathVariable Long id,
                                                    @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                    @Valid @RequestBody SupplierRequest request) {
        SupplierResponse s = service.replace(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(s.version())).body(s);
    }

    /**
     * Partial update; accepts {@code application/json} and {@code application/merge-patch+json}.
     *
     * @param id      supplier id
     * @param ifMatch optional {@code If-Match}
     * @param request fields to change
     * @return 200 with the new ETag
     */
    @PatchMapping(path = "/{id}", consumes = {MediaType.APPLICATION_JSON_VALUE, MERGE_PATCH_JSON})
    public ResponseEntity<SupplierResponse> patch(@PathVariable Long id,
                                                  @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                  @Valid @RequestBody SupplierPatchRequest request) {
        SupplierResponse s = service.patch(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(s.version())).body(s);
    }

    /**
     * @param id supplier id
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    /**
     * Nested resource {@code GET /suppliers/{id}/products}.
     *
     * @param id supplier id
     * @return products the supplier delivers
     */
    @GetMapping("/{id}/products")
    public List<ProductResponse> products(@PathVariable Long id) {
        return service.products(id);
    }
}

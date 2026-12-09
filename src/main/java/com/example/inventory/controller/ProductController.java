package com.example.inventory.controller;

import com.example.inventory.dto.BulkOperationResponse;
import com.example.inventory.dto.BulkStatusRequest;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.PriceAdjustmentRequest;
import com.example.inventory.dto.ProductPatchRequest;
import com.example.inventory.dto.ProductRequest;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.SupplierResponse;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.exception.InvalidRequestException;
import com.example.inventory.service.ProductService;
import com.example.inventory.util.ETags;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.MatrixVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * {@code /api/v1/products}: the richest controller of the POC. It shows, in one place:
 *
 * <table>
 *   <caption>Spring MVC features used</caption>
 *   <tr><th>Feature</th><th>Endpoint</th></tr>
 *   <tr><td>GET with many optional {@code @RequestParam}s, paging and sorting</td><td>{@code GET /products}</td></tr>
 *   <tr><td>{@code @PathVariable}, {@code If-None-Match} &rarr; 304, {@code ETag}</td><td>{@code GET /products/{id}}</td></tr>
 *   <tr><td>{@code @MatrixVariable}</td><td>{@code GET /products/by-status/ACTIVE;categoryId=1;minPrice=10}</td></tr>
 *   <tr><td>explicit {@code HEAD}</td><td>{@code HEAD /products/sku/{sku}}</td></tr>
 *   <tr><td>explicit {@code OPTIONS} with {@code Allow}</td><td>{@code OPTIONS /products}</td></tr>
 *   <tr><td>POST &rarr; 201 + {@code Location}</td><td>{@code POST /products}</td></tr>
 *   <tr><td>bulk create (JDBC batching)</td><td>{@code POST /products/bulk}</td></tr>
 *   <tr><td>PUT / PATCH / DELETE with {@code If-Match}</td><td>{@code /products/{id}}</td></tr>
 *   <tr><td>bulk updates (CriteriaUpdate, JPQL)</td><td>{@code PATCH /products/prices}, {@code PATCH /products/status}</td></tr>
 *   <tr><td>nested many-to-many sub-resource</td><td>{@code /products/{id}/suppliers/{supplierId}}</td></tr>
 *   <tr><td>file download (CSV, {@code Content-Disposition})</td><td>{@code GET /products/export}</td></tr>
 *   <tr><td>file upload ({@code multipart/form-data}, {@link MultipartFile})</td><td>{@code POST /products/import}</td></tr>
 * </table>
 */
@RestController
@RequestMapping(path = ApiPaths.PRODUCTS, produces = MediaType.APPLICATION_JSON_VALUE)
public class ProductController {

    /** Media type of the CSV export. */
    public static final String TEXT_CSV = "text/csv";

    private final ProductService service;

    /** @param service product service */
    public ProductController(ProductService service) {
        this.service = service;
    }

    /**
     * {@code GET /products?name=mouse&categoryId=1&status=ACTIVE&minPrice=10&lowStock=true&page=0&size=20&sort=unitPrice,desc}
     *
     * <p>Every filter is optional. Spring converts the text parameters to {@code Long}, {@code BigDecimal}
     * and the {@link ProductStatus} enum; a bad value (e.g. {@code status=FOO}) gives HTTP 400.</p>
     *
     * @param name        name contains (case-insensitive)
     * @param categoryId  category id
     * @param supplierId  supplier id
     * @param warehouseId only products stocked in this warehouse
     * @param status      status
     * @param minPrice    minimum unit price
     * @param maxPrice    maximum unit price
     * @param lowStock    only products below their re-order level
     * @param pageable    paging and sorting (id, sku, name, unitPrice, reorderLevel, status, createdAt,
     *                    updatedAt, categoryName)
     * @return one page of products
     */
    @GetMapping
    public PageResponse<ProductResponse> search(
            @RequestParam(required = false) @Size(max = 100) String name,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice,
            @RequestParam(defaultValue = "false") boolean lowStock,
            @PageableDefault(size = 20, sort = "sku") Pageable pageable) {
        ProductSearchCriteria criteria = new ProductSearchCriteria(name, categoryId, supplierId, warehouseId, status,
                minPrice, maxPrice, lowStock);
        return service.search(criteria, pageable);
    }

    /**
     * <b>{@code @MatrixVariable}</b>: name=value pairs inside a path segment, separated by {@code ;}.
     * Example: {@code GET /products/by-status/ACTIVE;categoryId=1;minPrice=10;maxPrice=100}.
     *
     * @param status     path variable (the part before the first {@code ;})
     * @param categoryId optional matrix variable
     * @param minPrice   optional matrix variable
     * @param maxPrice   optional matrix variable
     * @param pageable   paging and sorting
     * @return one page of products
     */
    @GetMapping("/by-status/{status}")
    public PageResponse<ProductResponse> byStatus(
            @PathVariable ProductStatus status,
            @MatrixVariable(pathVar = "status", required = false) Long categoryId,
            @MatrixVariable(pathVar = "status", required = false) BigDecimal minPrice,
            @MatrixVariable(pathVar = "status", required = false) BigDecimal maxPrice,
            @PageableDefault(size = 20, sort = "sku") Pageable pageable) {
        return service.search(new ProductSearchCriteria(null, categoryId, null, null, status, minPrice, maxPrice,
                false), pageable);
    }

    /**
     * {@code GET /products/{id}} with <b>conditional GET</b>: if {@code If-None-Match} carries the current
     * ETag the answer is <b>304 Not Modified</b> without a body.
     *
     * @param id          product id
     * @param ifNoneMatch optional {@code If-None-Match}
     * @return 200 with body and ETag, or 304
     */
    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> get(@PathVariable Long id,
                                               @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false)
                                               String ifNoneMatch) {
        ProductResponse p = service.get(id);
        String etag = ETags.of(p.version());
        if (ETags.matches(ifNoneMatch, p.version())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(p);
    }

    /**
     * Explicit <b>{@code HEAD}</b>: "does this SKU exist?" without transferring a body.
     * (Spring also answers HEAD automatically for every GET mapping.)
     *
     * @param sku SKU
     * @return 200 if it exists, 404 otherwise; never a body
     */
    @RequestMapping(path = "/sku/{sku}", method = RequestMethod.HEAD)
    public ResponseEntity<Void> skuExists(@PathVariable @Pattern(regexp = "^[A-Z]{3}-\\d{4}$") String sku) {
        return service.existsBySku(sku) ? ResponseEntity.ok().build() : ResponseEntity.notFound().build();
    }

    /**
     * Explicit <b>{@code OPTIONS}</b> on the collection: tells clients which methods it supports.
     *
     * @return 204 with {@code Allow} and {@code Accept-Patch}
     */
    @RequestMapping(method = RequestMethod.OPTIONS)
    public ResponseEntity<Void> options() {
        return ResponseEntity.noContent()
                .allow(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.POST, HttpMethod.OPTIONS)
                .header("Accept-Patch", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * {@code POST /products}
     *
     * @param request new product
     * @return 201 Created with {@code Location} and {@code ETag}
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse p = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(p.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(p.version())).body(p);
    }

    /**
     * {@code POST /products/bulk}: create up to 1000 products in one transaction (JDBC batch inserts).
     * {@code List<@Valid ProductRequest>} validates every element.
     *
     * @param requests new products
     * @return 201 with the created products
     */
    @PostMapping(path = "/bulk", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public List<ProductResponse> bulkCreate(
            @RequestBody @NotEmpty @Size(max = ProductService.MAX_BULK) List<@Valid ProductRequest> requests) {
        return service.bulkCreate(requests);
    }

    /**
     * {@code PUT /products/{id}}: full update.
     *
     * @param id      product id
     * @param ifMatch optional {@code If-Match}; a stale value gives 412
     * @param request all fields
     * @return 200 with the new ETag
     */
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProductResponse> update(@PathVariable Long id,
                                                  @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                  @Valid @RequestBody ProductRequest request) {
        ProductResponse p = service.update(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * {@code PATCH /products/{id}}: partial update.
     *
     * @param id      product id
     * @param ifMatch optional {@code If-Match}
     * @param request fields to change
     * @return 200 with the new ETag
     */
    @PatchMapping(path = "/{id}", consumes = {MediaType.APPLICATION_JSON_VALUE, SupplierController.MERGE_PATCH_JSON})
    public ResponseEntity<ProductResponse> patch(@PathVariable Long id,
                                                 @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                 @Valid @RequestBody ProductPatchRequest request) {
        ProductResponse p = service.patch(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * {@code DELETE /products/{id}}
     *
     * @param id      product id
     * @param ifMatch optional {@code If-Match}
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,
                       @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        service.delete(id, ifMatch);
    }

    /**
     * {@code PATCH /products/prices}: bulk price change (Criteria API {@code CriteriaUpdate}).
     *
     * @param request category and percentage
     * @return number of products changed
     */
    @PatchMapping(path = "/prices", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BulkOperationResponse adjustPrices(@Valid @RequestBody PriceAdjustmentRequest request) {
        return service.adjustPrices(request);
    }

    /**
     * {@code PATCH /products/status}: bulk status change (JPQL {@code @Modifying} UPDATE).
     *
     * @param request ids and status
     * @return number of products changed
     */
    @PatchMapping(path = "/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BulkOperationResponse changeStatus(@Valid @RequestBody BulkStatusRequest request) {
        return service.changeStatus(request);
    }

    /**
     * @param id product id
     * @return the product's suppliers
     */
    @GetMapping("/{id}/suppliers")
    public List<SupplierResponse> suppliers(@PathVariable Long id) {
        return service.suppliers(id);
    }

    /**
     * {@code PUT /products/{id}/suppliers/{supplierId}}: idempotent link of the many-to-many.
     *
     * @param id         product id
     * @param supplierId supplier id
     * @return 201 when the link was created, 204 when it already existed
     */
    @PutMapping("/{id}/suppliers/{supplierId}")
    public ResponseEntity<Void> linkSupplier(@PathVariable Long id, @PathVariable Long supplierId) {
        return service.linkSupplier(id, supplierId)
                ? ResponseEntity.status(HttpStatus.CREATED).build()
                : ResponseEntity.noContent().build();
    }

    /**
     * {@code DELETE /products/{id}/suppliers/{supplierId}}
     *
     * @param id         product id
     * @param supplierId supplier id
     */
    @DeleteMapping("/{id}/suppliers/{supplierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkSupplier(@PathVariable Long id, @PathVariable Long supplierId) {
        service.unlinkSupplier(id, supplierId);
    }

    /**
     * @param id product id
     * @return stock of the product per warehouse
     */
    @GetMapping("/{id}/stock")
    public List<StockItemResponse> stock(@PathVariable Long id) {
        return service.stock(id);
    }

    /**
     * {@code GET /products/export}: CSV download. Same filters as the search; returns all rows.
     *
     * @param categoryId optional category filter
     * @param status     optional status filter
     * @param pageable   only the sort is used
     * @return {@code text/csv} attachment {@code products.csv}
     */
    @GetMapping(path = "/export", produces = TEXT_CSV)
    public ResponseEntity<byte[]> exportCsv(@RequestParam(required = false) Long categoryId,
                                            @RequestParam(required = false) ProductStatus status,
                                            @PageableDefault(sort = "sku") Pageable pageable) {
        String csv = service.exportCsv(new ProductSearchCriteria(null, categoryId, null, null, status, null, null,
                false), pageable.getSort());
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("products.csv").build().toString())
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * {@code POST /products/import}: CSV upload as {@code multipart/form-data} with a part named {@code file}.
     *
     * @param file the uploaded CSV (max 1 MB, see {@code spring.servlet.multipart})
     * @return 201 with the number of imported products
     * @throws IOException if the upload cannot be read
     */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public BulkOperationResponse importCsv(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new InvalidRequestException("The uploaded file is empty");
        }
        return service.importCsv(file.getInputStream());
    }
}

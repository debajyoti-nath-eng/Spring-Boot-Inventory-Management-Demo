package com.example.inventory.controller;

import com.example.inventory.dto.CategoryRequest;
import com.example.inventory.dto.CategoryResponse;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.service.CategoryService;
import com.example.inventory.util.ETags;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * {@code /api/v1/categories}: classic CRUD plus the nested collection {@code /{id}/products}.
 *
 * <p><b>Spring feature: {@code @RestController}</b> = {@code @Controller} + {@code @ResponseBody}: return
 * values are written to the response body as JSON by Jackson. {@code @RequestMapping} on the class sets the
 * common path prefix and the default {@code produces} media type.</p>
 */
@RestController
@RequestMapping(path = ApiPaths.CATEGORIES, produces = MediaType.APPLICATION_JSON_VALUE)
public class CategoryController {

    private final CategoryService service;

    /** @param service category service */
    public CategoryController(CategoryService service) {
        this.service = service;
    }

    /**
     * {@code GET /categories?page=0&size=20&sort=name,asc}
     *
     * <p><b>Spring Data web feature:</b> a {@link Pageable} parameter is filled from {@code page},
     * {@code size} and {@code sort}; {@code @PageableDefault} supplies defaults.</p>
     *
     * @param pageable paging and sorting
     * @return one page of categories
     */
    @GetMapping
    public PageResponse<CategoryResponse> list(@PageableDefault(size = 20, sort = "name") Pageable pageable) {
        return service.list(pageable);
    }

    /**
     * {@code GET /categories/{id}}
     *
     * @param id category id ({@code @PathVariable} binds the {@code {id}} URI template variable)
     * @return 200 with ETag
     */
    @GetMapping("/{id}")
    public ResponseEntity<CategoryResponse> get(@PathVariable Long id) {
        CategoryResponse c = service.get(id);
        return ResponseEntity.ok().eTag(ETags.of(c.version())).body(c);
    }

    /**
     * {@code POST /categories}
     *
     * @param request body, validated with {@code @Valid}
     * @return 201 Created, {@code Location} of the new resource and its ETag
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CategoryRequest request) {
        CategoryResponse c = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(c.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(c.version())).body(c);
    }

    /**
     * {@code PUT /categories/{id}}
     *
     * @param id      category id
     * @param ifMatch optional {@code If-Match} ({@code @RequestHeader})
     * @param request new values
     * @return 200 with the new ETag
     */
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CategoryResponse> update(@PathVariable Long id,
                                                   @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                                   @Valid @RequestBody CategoryRequest request) {
        CategoryResponse c = service.update(id, request, ifMatch);
        return ResponseEntity.ok().eTag(ETags.of(c.version())).body(c);
    }

    /**
     * {@code DELETE /categories/{id}}
     *
     * @param id category id
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    /**
     * Nested resource {@code GET /categories/{id}/products}.
     *
     * @param id       category id
     * @param pageable paging and sorting
     * @return one page of the category's products
     */
    @GetMapping("/{id}/products")
    public PageResponse<ProductResponse> products(@PathVariable Long id,
                                                  @PageableDefault(size = 20, sort = "sku", direction = Sort.Direction.ASC)
                                                  Pageable pageable) {
        return service.products(id, pageable);
    }
}

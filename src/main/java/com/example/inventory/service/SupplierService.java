package com.example.inventory.service;

import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.SupplierPatchRequest;
import com.example.inventory.dto.SupplierRequest;
import com.example.inventory.dto.SupplierResponse;
import com.example.inventory.entity.Supplier;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.util.ETags;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.SupplierRepository;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for suppliers, including a partial update (PATCH).
 */
@Service
@Transactional(readOnly = true)
public class SupplierService {

    private final SupplierRepository suppliers;
    private final ProductRepository products;

    /**
     * @param suppliers supplier repository
     * @param products  product repository
     */
    public SupplierService(SupplierRepository suppliers, ProductRepository products) {
        this.suppliers = suppliers;
        this.products = products;
    }

    /**
     * Picks a derived query depending on which filter is present.
     *
     * @param active   optional active filter
     * @param name     optional name fragment
     * @param pageable page, size and sort
     * @return one page of suppliers
     */
    public PageResponse<SupplierResponse> list(Boolean active, String name, Pageable pageable) {
        Page<Supplier> page;
        if (name != null && !name.isBlank()) {
            page = suppliers.findByNameContainingIgnoreCase(name.trim(), pageable);
        } else if (active != null) {
            page = suppliers.findByActive(active, pageable);
        } else {
            page = suppliers.findAll(pageable);
        }
        return PageResponse.of(page, InventoryMapper::toResponse);
    }

    /**
     * @param id supplier id
     * @return the supplier
     */
    public SupplierResponse get(Long id) {
        return InventoryMapper.toResponse(find(id));
    }

    /**
     * @param request new supplier
     * @return the created supplier
     */
    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        if (suppliers.existsByCode(request.code())) {
            throw new ConflictException("Supplier code '" + request.code() + "' already exists");
        }
        Supplier s = new Supplier(request.code(), request.name(), request.email(), request.phone());
        s.setActive(request.active() == null || request.active());
        return InventoryMapper.toResponse(suppliers.saveAndFlush(s));
    }

    /**
     * Full replacement ({@code PUT}): every field takes the request's value.
     *
     * @param id      supplier id
     * @param request new values
     * @param ifMatch optional {@code If-Match}
     * @return the updated supplier
     */
    @Transactional
    public SupplierResponse replace(Long id, SupplierRequest request, String ifMatch) {
        Supplier s = find(id);
        ETags.checkIfMatch(ifMatch, s.getVersion());
        if (suppliers.existsByCodeAndIdNot(request.code(), id)) {
            throw new ConflictException("Supplier code '" + request.code() + "' already exists");
        }
        s.setCode(request.code());
        s.setName(request.name());
        s.setEmail(request.email());
        s.setPhone(request.phone());
        s.setActive(request.active() == null || request.active());
        return InventoryMapper.toResponse(suppliers.saveAndFlush(s));
    }

    /**
     * Partial update ({@code PATCH}): only non-null fields are applied.
     *
     * @param id      supplier id
     * @param request fields to change
     * @param ifMatch optional {@code If-Match}
     * @return the updated supplier
     */
    @Transactional
    public SupplierResponse patch(Long id, SupplierPatchRequest request, String ifMatch) {
        Supplier s = find(id);
        ETags.checkIfMatch(ifMatch, s.getVersion());
        if (request.name() != null) {
            s.setName(request.name());
        }
        if (request.email() != null) {
            s.setEmail(request.email());
        }
        if (request.phone() != null) {
            s.setPhone(request.phone());
        }
        if (request.active() != null) {
            s.setActive(request.active());
        }
        return InventoryMapper.toResponse(suppliers.saveAndFlush(s));
    }

    /**
     * @param id supplier id
     * @throws ConflictException if products are still linked
     */
    @Transactional
    public void delete(Long id) {
        Supplier s = find(id);
        long linked = suppliers.countProducts(id);
        if (linked > 0) {
            throw new ConflictException("Supplier " + id + " is linked to " + linked + " product(s); unlink them first");
        }
        suppliers.delete(s);
    }

    /**
     * Nested resource {@code /suppliers/{id}/products}.
     *
     * @param id supplier id
     * @return products delivered by the supplier
     */
    public List<ProductResponse> products(Long id) {
        find(id);
        return products.findBySupplierId(id).stream().map(InventoryMapper::toListItem).toList();
    }

    private Supplier find(Long id) {
        return suppliers.findById(id).orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
    }
}

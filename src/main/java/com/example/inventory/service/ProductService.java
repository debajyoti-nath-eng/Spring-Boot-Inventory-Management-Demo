package com.example.inventory.service;

import com.example.inventory.config.JpaConfig;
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
import com.example.inventory.entity.Category;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.entity.Supplier;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.InvalidReferenceException;
import com.example.inventory.exception.InvalidRequestException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.mapper.InventoryMapper;
import com.example.inventory.repository.CategoryRepository;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.StockMovementRepository;
import com.example.inventory.repository.SupplierRepository;
import com.example.inventory.util.CsvSupport;
import com.example.inventory.util.ETags;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for products: CRUD, partial update, bulk create (JDBC batching), bulk updates
 * ({@code CriteriaUpdate} and JPQL), supplier links (many-to-many), CSV export and import.
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    /** Maximum rows accepted by one bulk create or CSV import. */
    public static final int MAX_BULK = 1000;
    /** Flush interval for manual batching; matches {@code hibernate.jdbc.batch_size}. */
    static final int BATCH_SIZE = 50;
    private static final String PRODUCT = "Product";
    private static final String CSV_HEADER = "id,sku,name,category,unitPrice,reorderLevel,status";
    private static final String IMPORT_HEADER = "sku,name,unitPrice,reorderLevel,categoryId";

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final SupplierRepository suppliers;
    private final StockItemRepository stock;
    private final StockMovementRepository movements;
    private final Validator validator;

    /**
     * @param products   product repository
     * @param categories category repository
     * @param suppliers  supplier repository
     * @param stock      stock item repository
     * @param movements  stock movement repository
     * @param validator  Bean Validation validator (validates CSV rows programmatically)
     */
    public ProductService(ProductRepository products, CategoryRepository categories, SupplierRepository suppliers,
                          StockItemRepository stock, StockMovementRepository movements, Validator validator) {
        this.products = products;
        this.categories = categories;
        this.suppliers = suppliers;
        this.stock = stock;
        this.movements = movements;
        this.validator = validator;
    }

    // ------------------------------------------------------------------ queries

    /**
     * Dynamic, paged search (Criteria API).
     *
     * @param criteria filters
     * @param pageable page, size and sort
     * @return one page of products
     */
    public PageResponse<ProductResponse> search(ProductSearchCriteria criteria, Pageable pageable) {
        return PageResponse.of(products.search(criteria, pageable), InventoryMapper::toListItem);
    }

    /**
     * @param id product id
     * @return the product with category and suppliers (one SELECT with fetch joins)
     */
    public ProductResponse get(Long id) {
        return InventoryMapper.toResponse(findDetailed(id));
    }

    /**
     * @param sku SKU
     * @return {@code true} if a product with this SKU exists (used by {@code HEAD})
     */
    public boolean existsBySku(String sku) {
        return products.existsBySku(sku);
    }

    /**
     * @param id product id
     * @return suppliers of the product
     */
    public List<SupplierResponse> suppliers(Long id) {
        requireExists(id);
        return suppliers.findByProductId(id).stream().map(InventoryMapper::toResponse).toList();
    }

    /**
     * @param id product id
     * @return stock of the product per warehouse
     */
    public List<StockItemResponse> stock(Long id) {
        requireExists(id);
        return stock.findByProductIdOrderByWarehouseCodeAsc(id).stream().map(InventoryMapper::toResponse).toList();
    }

    // ------------------------------------------------------------------ single-row writes

    /**
     * @param request new product
     * @return the created product
     * @throws ConflictException         if the SKU is taken
     * @throws InvalidReferenceException if the category or a supplier does not exist
     */
    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (products.existsBySku(request.sku())) {
            throw new ConflictException("SKU '" + request.sku() + "' already exists");
        }
        Product p = newProduct(request, category(request.categoryId()));
        linkSuppliers(p, request.supplierIds());
        products.saveAndFlush(p);
        return InventoryMapper.toResponse(p);
    }

    /**
     * Full update ({@code PUT}). The supplier list is replaced when {@code supplierIds} is present.
     *
     * @param id      product id
     * @param request new values
     * @param ifMatch optional {@code If-Match}
     * @return the updated product
     */
    @Transactional
    public ProductResponse update(Long id, ProductRequest request, String ifMatch) {
        Product p = findDetailed(id);
        ETags.checkIfMatch(ifMatch, p.getVersion());
        if (!p.getSku().equals(request.sku()) && products.existsBySku(request.sku())) {
            throw new ConflictException("SKU '" + request.sku() + "' already exists");
        }
        p.setSku(request.sku());
        p.setName(request.name());
        p.setDescription(request.description());
        p.setUnitPrice(request.unitPrice());
        p.setReorderLevel(request.reorderLevel());
        p.setStatus(request.status() == null ? ProductStatus.ACTIVE : request.status());
        p.setCategory(category(request.categoryId()));
        if (request.supplierIds() != null) {
            new HashSet<>(p.getSuppliers()).forEach(p::removeSupplier);
            linkSuppliers(p, request.supplierIds());
        }
        products.saveAndFlush(p);
        return InventoryMapper.toResponse(p);
    }

    /**
     * Partial update ({@code PATCH}): only non-null fields are applied.
     *
     * @param id      product id
     * @param request fields to change
     * @param ifMatch optional {@code If-Match}
     * @return the updated product
     */
    @Transactional
    public ProductResponse patch(Long id, ProductPatchRequest request, String ifMatch) {
        Product p = findDetailed(id);
        ETags.checkIfMatch(ifMatch, p.getVersion());
        if (request.name() != null) {
            p.setName(request.name());
        }
        if (request.description() != null) {
            p.setDescription(request.description());
        }
        if (request.unitPrice() != null) {
            p.setUnitPrice(request.unitPrice());
        }
        if (request.reorderLevel() != null) {
            p.setReorderLevel(request.reorderLevel());
        }
        if (request.status() != null) {
            p.setStatus(request.status());
        }
        if (request.categoryId() != null) {
            p.setCategory(category(request.categoryId()));
        }
        products.saveAndFlush(p);
        return InventoryMapper.toResponse(p);
    }

    /**
     * Deletes a product that has never had stock. Products with history should be DISCONTINUED instead,
     * so the stock journal stays complete.
     *
     * @param id      product id
     * @param ifMatch optional {@code If-Match}
     */
    @Transactional
    public void delete(Long id, String ifMatch) {
        Product p = findDetailed(id);
        ETags.checkIfMatch(ifMatch, p.getVersion());
        if (movements.existsByProductId(id)) {
            throw new ConflictException("Product " + id + " has stock history; set its status to DISCONTINUED instead");
        }
        new HashSet<>(p.getSuppliers()).forEach(p::removeSupplier);   // removes the join-table rows
        products.delete(p);
    }

    /**
     * Links a supplier ({@code PUT /products/{id}/suppliers/{supplierId}}); idempotent.
     *
     * @param id         product id
     * @param supplierId supplier id
     * @return {@code true} if a new link was created, {@code false} if it already existed
     */
    @Transactional
    public boolean linkSupplier(Long id, Long supplierId) {
        Product p = findDetailed(id);
        Supplier s = suppliers.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", supplierId));
        if (p.getSuppliers().contains(s)) {
            return false;
        }
        p.addSupplier(s);
        return true;
    }

    /**
     * Removes a supplier link ({@code DELETE /products/{id}/suppliers/{supplierId}}).
     *
     * @param id         product id
     * @param supplierId supplier id
     * @throws ResourceNotFoundException if the product is not linked to that supplier
     */
    @Transactional
    public void unlinkSupplier(Long id, Long supplierId) {
        Product p = findDetailed(id);
        Supplier s = p.getSuppliers().stream().filter(x -> x.getId().equals(supplierId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Supplier link", id + "/" + supplierId));
        p.removeSupplier(s);
    }

    // ------------------------------------------------------------------ bulk operations

    /**
     * <b>Batch insert</b> with {@code saveAll}: Hibernate groups the INSERTs into JDBC batches of
     * {@code hibernate.jdbc.batch_size}. All rows are created or none (one transaction).
     *
     * @param requests new products (1 to {@value #MAX_BULK})
     * @return the created products
     */
    @Transactional
    public List<ProductResponse> bulkCreate(List<ProductRequest> requests) {
        List<Product> entities = toNewProducts(requests);
        return products.saveAll(entities).stream().map(InventoryMapper::toResponse).toList();
    }

    /**
     * {@code CriteriaUpdate}: percentage price change for many products in one SQL UPDATE.
     *
     * @param request category (optional) and percentage
     * @return number of products changed
     */
    @Transactional
    public BulkOperationResponse adjustPrices(PriceAdjustmentRequest request) {
        if (request.categoryId() != null) {
            category(request.categoryId());
        }
        int n = products.adjustPrices(request.categoryId(), request.percentage(), JpaConfig.SYSTEM_AUDITOR);
        return new BulkOperationResponse("price-adjustment", n);
    }

    /**
     * JPQL {@code @Modifying} bulk UPDATE of the status.
     *
     * @param request ids and new status
     * @return number of products changed
     */
    @Transactional
    public BulkOperationResponse changeStatus(BulkStatusRequest request) {
        int n = products.updateStatus(request.productIds(), request.status(), Instant.now(),
                JpaConfig.SYSTEM_AUDITOR);
        return new BulkOperationResponse("status-change", n);
    }

    // ------------------------------------------------------------------ CSV

    /**
     * Exports products as CSV (RFC 4180, UTF-8, formula-injection safe).
     *
     * @param criteria filters
     * @param sort     order
     * @return the CSV document
     */
    public String exportCsv(ProductSearchCriteria criteria, Sort sort) {
        StringBuilder csv = new StringBuilder(CSV_HEADER).append("\r\n");
        for (Product p : products.searchAll(criteria, sort)) {
            csv.append(p.getId()).append(',')
                    .append(CsvSupport.cell(p.getSku())).append(',')
                    .append(CsvSupport.cell(p.getName())).append(',')
                    .append(CsvSupport.cell(p.getCategory().getName())).append(',')
                    .append(p.getUnitPrice().toPlainString()).append(',')
                    .append(p.getReorderLevel()).append(',')
                    .append(p.getStatus()).append("\r\n");
        }
        return csv.toString();
    }

    /**
     * Imports products from a CSV upload with header {@value #IMPORT_HEADER}. Every row is validated with
     * the same Bean Validation rules as the JSON API; any error rejects the whole file. Rows are written
     * with manual batching ({@code persist} + {@code flush}/{@code clear} every {@value #BATCH_SIZE}).
     *
     * @param in CSV content (UTF-8)
     * @return number of products imported
     * @throws IOException if the upload cannot be read
     */
    @Transactional
    public BulkOperationResponse importCsv(InputStream in) throws IOException {
        List<ProductRequest> requests = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null || !IMPORT_HEADER.equalsIgnoreCase(header.replace("﻿", "").trim())) {
                throw new InvalidRequestException("The first line must be the header: " + IMPORT_HEADER);
            }
            String line;
            int lineNo = 1;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.isBlank()) {
                    continue;
                }
                requests.add(parseRow(line, lineNo));
            }
        }
        if (requests.isEmpty()) {
            throw new InvalidRequestException("The file contains no product rows");
        }
        List<Product> entities = toNewProducts(requests);
        products.persistInBatches(entities, BATCH_SIZE);
        return new BulkOperationResponse("csv-import", entities.size());
    }

    private ProductRequest parseRow(String line, int lineNo) {
        List<String> f = CsvSupport.parseLine(line);
        if (f.size() != 5) {
            throw new InvalidRequestException("Line " + lineNo + ": expected 5 fields but found " + f.size());
        }
        ProductRequest r;
        try {
            r = new ProductRequest(f.get(0), f.get(1), null, new BigDecimal(f.get(2)), Integer.valueOf(f.get(3)),
                    null, Long.valueOf(f.get(4)), null);
        } catch (NumberFormatException e) {
            throw new InvalidRequestException("Line " + lineNo + ": unitPrice, reorderLevel and categoryId must be numbers");
        }
        Set<ConstraintViolation<ProductRequest>> violations = validator.validate(r);
        if (!violations.isEmpty()) {
            String msg = violations.stream().map(v -> v.getPropertyPath() + " " + v.getMessage()).sorted()
                    .collect(Collectors.joining("; "));
            throw new InvalidRequestException("Line " + lineNo + ": " + msg);
        }
        return r;
    }

    // ------------------------------------------------------------------ helpers

    private List<Product> toNewProducts(List<ProductRequest> requests) {
        if (requests.size() > MAX_BULK) {
            throw new InvalidRequestException("At most " + MAX_BULK + " products per request");
        }
        Set<String> skus = new HashSet<>();
        Map<Long, Category> categoryCache = new HashMap<>();
        List<Product> result = new ArrayList<>(requests.size());
        for (ProductRequest r : requests) {
            if (!skus.add(r.sku())) {
                throw new ConflictException("SKU '" + r.sku() + "' appears more than once in the request");
            }
            if (products.existsBySku(r.sku())) {
                throw new ConflictException("SKU '" + r.sku() + "' already exists");
            }
            Product p = newProduct(r, categoryCache.computeIfAbsent(r.categoryId(), this::category));
            linkSuppliers(p, r.supplierIds());
            result.add(p);
        }
        return result;
    }

    private static Product newProduct(ProductRequest r, Category category) {
        Product p = new Product(r.sku(), r.name(), r.unitPrice(), r.reorderLevel(), category);
        p.setDescription(r.description());
        p.setStatus(r.status() == null ? ProductStatus.ACTIVE : r.status());
        return p;
    }

    private void linkSuppliers(Product p, Set<Long> supplierIds) {
        if (supplierIds == null || supplierIds.isEmpty()) {
            return;
        }
        List<Supplier> found = suppliers.findAllById(supplierIds);
        if (found.size() != supplierIds.size()) {
            Set<Long> missing = new HashSet<>(supplierIds);
            found.forEach(s -> missing.remove(s.getId()));
            throw new InvalidReferenceException("supplierIds", missing);
        }
        found.forEach(p::addSupplier);
    }

    private Category category(Long id) {
        return categories.findById(id).orElseThrow(() -> new InvalidReferenceException("categoryId", id));
    }

    private Product findDetailed(Long id) {
        return products.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException(PRODUCT, id));
    }

    private void requireExists(Long id) {
        if (!products.existsById(id)) {
            throw new ResourceNotFoundException(PRODUCT, id);
        }
    }
}

package com.example.inventory.service;

import static com.example.inventory.service.InventoryServiceTest.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.inventory.dto.BulkOperationResponse;
import com.example.inventory.dto.ProductPatchRequest;
import com.example.inventory.dto.ProductRequest;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.entity.Category;
import com.example.inventory.entity.Product;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.entity.Supplier;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.InvalidReferenceException;
import com.example.inventory.exception.InvalidRequestException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.repository.CategoryRepository;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.repository.StockMovementRepository;
import com.example.inventory.repository.SupplierRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Sort;

/**
 * Mockito unit test of {@link ProductService}: business rules, partial update, bulk create and the CSV
 * import/export, without Spring or a database. The Bean Validation {@code Validator} is real.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductServiceTest {

    @Mock
    private ProductRepository products;
    @Mock
    private CategoryRepository categories;
    @Mock
    private SupplierRepository suppliers;
    @Mock
    private StockItemRepository stock;
    @Mock
    private StockMovementRepository movements;

    private ValidatorFactory validatorFactory;
    private ProductService service;
    private Category office;
    private Supplier acme;

    @BeforeEach
    void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        service = new ProductService(products, categories, suppliers, stock, movements, validatorFactory.getValidator());
        office = withId(new Category("Office Supplies", null), 2);
        acme = withId(new Supplier("SUP-ACME", "Acme", null, null), 1);
        when(categories.findById(2L)).thenReturn(Optional.of(office));
        when(products.saveAndFlush(any(Product.class))).thenAnswer(inv -> withId(inv.getArgument(0), 1001));
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    private static ProductRequest request(String sku, Set<Long> supplierIds) {
        return new ProductRequest(sku, "Pen", null, new BigDecimal("1.50"), 10, null, 2L, supplierIds);
    }

    private Product existing() {
        Product p = withId(new Product("OFF-2001", "Paper", new BigDecimal("5.49"), 200, office), 4);
        p.setVersion(0L);
        when(products.findDetailedById(4L)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void createLinksSuppliersAndDefaultsToActive() {
        when(suppliers.findAllById(Set.of(1L))).thenReturn(List.of(acme));

        ProductResponse p = service.create(request("OFF-2100", Set.of(1L)));

        assertThat(p.status()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(p.categoryName()).isEqualTo("Office Supplies");
        assertThat(p.suppliers()).extracting(ProductResponse.SupplierRef::code).containsExactly("SUP-ACME");
        assertThat(acme.getProducts()).hasSize(1);   // both sides of the many-to-many were updated
    }

    @Test
    void createRejectsDuplicateSkuUnknownCategoryAndUnknownSuppliers() {
        when(products.existsBySku("OFF-2001")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request("OFF-2001", null))).isInstanceOf(ConflictException.class);

        when(categories.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(request("OFF-2100", null)))
                .isInstanceOf(InvalidReferenceException.class).hasMessageContaining("categoryId");

        when(categories.findById(2L)).thenReturn(Optional.of(office));
        when(suppliers.findAllById(Set.of(1L, 9L))).thenReturn(List.of(acme));
        assertThatThrownBy(() -> service.create(request("OFF-2100", Set.of(1L, 9L))))
                .isInstanceOf(InvalidReferenceException.class).hasMessageContaining("[9]");
    }

    @Test
    void patchChangesOnlyPresentFields() {
        Product p = existing();

        service.patch(4L, new ProductPatchRequest(null, "New text", new BigDecimal("6.00"), null,
                ProductStatus.DISCONTINUED, null), "\"0\"");

        assertThat(p.getName()).isEqualTo("Paper");
        assertThat(p.getDescription()).isEqualTo("New text");
        assertThat(p.getUnitPrice()).isEqualByComparingTo("6.00");
        assertThat(p.getReorderLevel()).isEqualTo(200);
        assertThat(p.getStatus()).isEqualTo(ProductStatus.DISCONTINUED);
    }

    @Test
    void updateReplacesSuppliersAndChecksSkuUniqueness() {
        Product p = existing();
        p.addSupplier(acme);
        Supplier globex = withId(new Supplier("SUP-GLOBEX", "Globex", null, null), 2);
        when(suppliers.findAllById(Set.of(2L))).thenReturn(List.of(globex));

        service.update(4L, request("OFF-2001", Set.of(2L)), null);
        assertThat(p.getSuppliers()).containsExactly(globex);
        assertThat(acme.getProducts()).isEmpty();

        when(products.existsBySku("OFF-2002")).thenReturn(true);
        assertThatThrownBy(() -> service.update(4L, request("OFF-2002", null), null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deleteIsRefusedWhenTheProductHasHistory() {
        existing();
        when(movements.existsByProductId(4L)).thenReturn(true);
        assertThatThrownBy(() -> service.delete(4L, null)).isInstanceOf(ConflictException.class);

        when(movements.existsByProductId(4L)).thenReturn(false);
        service.delete(4L, null);
        verify(products).delete(any(Product.class));
    }

    @Test
    void supplierLinksAreIdempotent() {
        Product p = existing();
        when(suppliers.findById(1L)).thenReturn(Optional.of(acme));

        assertThat(service.linkSupplier(4L, 1L)).isTrue();
        assertThat(service.linkSupplier(4L, 1L)).isFalse();
        service.unlinkSupplier(4L, 1L);
        assertThat(p.getSuppliers()).isEmpty();
        assertThatThrownBy(() -> service.unlinkSupplier(4L, 1L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void bulkCreateRejectsDuplicatesAndOversizedRequests() {
        assertThatThrownBy(() -> service.bulkCreate(List.of(request("OFF-2100", null), request("OFF-2100", null))))
                .isInstanceOf(ConflictException.class).hasMessageContaining("more than once");

        List<ProductRequest> tooMany = new ArrayList<>(Collections.nCopies(ProductService.MAX_BULK + 1,
                request("OFF-2100", null)));
        assertThatThrownBy(() -> service.bulkCreate(tooMany)).isInstanceOf(InvalidRequestException.class);

        when(products.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.bulkCreate(List.of(request("OFF-2100", null), request("OFF-2101", null)))).hasSize(2);
    }

    private static InputStream csv(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void importCsvValidatesEveryRowAndPersistsInBatches() throws Exception {
        String header = "sku,name,unitPrice,reorderLevel,categoryId\n";

        BulkOperationResponse ok = service.importCsv(csv("﻿" + header
                + "OFF-2100,\"Sticky Notes, yellow\",3.50,40,2\n\nOFF-2101,Highlighter,1.20,60,2\n"));
        assertThat(ok.affected()).isEqualTo(2);
        verify(products).persistInBatches(anyList(), anyInt());

        assertThatThrownBy(() -> service.importCsv(csv("wrong,header\n")))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("header");
        assertThatThrownBy(() -> service.importCsv(csv(header)))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("no product rows");
        assertThatThrownBy(() -> service.importCsv(csv(header + "OFF-2100,Pen,1.0\n")))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("Line 2: expected 5 fields");
        assertThatThrownBy(() -> service.importCsv(csv(header + "OFF-2100,Pen,cheap,1,2\n")))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("must be numbers");
        assertThatThrownBy(() -> service.importCsv(csv(header + "bad,,1.0,1,2\n")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Line 2:").hasMessageContaining("name must not be blank")
                .hasMessageContaining("sku must look like ELE-1001");
    }

    @Test
    void exportCsvWritesHeaderAndEscapedRows() {
        Product p = withId(new Product("OFF-2100", "=evil, \"quoted\"", new BigDecimal("3.50"), 40, office), 1001);
        when(products.searchAll(any(ProductSearchCriteria.class), any(Sort.class))).thenReturn(List.of(p));

        String csv = service.exportCsv(ProductSearchCriteria.none(), Sort.by("sku"));

        assertThat(csv).isEqualTo("id,sku,name,category,unitPrice,reorderLevel,status\r\n"
                + "1001,OFF-2100,\"'=evil, \"\"quoted\"\"\",Office Supplies,3.50,40,ACTIVE\r\n");
    }

    @Test
    void adjustPricesChecksTheCategory() {
        when(categories.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.adjustPrices(new com.example.inventory.dto.PriceAdjustmentRequest(9L, BigDecimal.TEN)))
                .isInstanceOf(InvalidReferenceException.class);
        verify(products, never()).adjustPrices(any(), any(), anyString());
    }
}

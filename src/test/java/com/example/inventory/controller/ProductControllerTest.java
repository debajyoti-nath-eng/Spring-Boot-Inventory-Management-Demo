package com.example.inventory.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.inventory.config.CorrelationIdFilter;
import com.example.inventory.dto.BulkOperationResponse;
import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.ProductPatchRequest;
import com.example.inventory.dto.ProductRequest;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.ProductSearchCriteria;
import com.example.inventory.entity.ProductStatus;
import com.example.inventory.exception.ConflictException;
import com.example.inventory.exception.InvalidReferenceException;
import com.example.inventory.exception.PreconditionFailedException;
import com.example.inventory.exception.ResourceNotFoundException;
import com.example.inventory.service.ProductService;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * <b>Web slice test</b> of {@link ProductController}.
 *
 * <ul>
 *   <li><b>{@code @WebMvcTest}</b> starts only the MVC layer (controllers, {@code @ControllerAdvice},
 *       filters, converters, validation); no JPA, no database.</li>
 *   <li><b>{@code @MockitoBean}</b> (Spring Framework 6.2+) puts a Mockito mock of {@link ProductService}
 *       into that context.</li>
 *   <li><b>{@link MockMvc}</b> sends requests through the real {@code DispatcherServlet}, so URL mapping,
 *       parameter binding, status codes, headers and the ProblemDetail error bodies are all tested.</li>
 * </ul>
 */
@WebMvcTest(ProductController.class)
class ProductControllerTest {

    private static final String BASE = ApiPaths.PRODUCTS;
    private static final String VALID = """
            {"sku":"ELE-1099","name":"Webcam","unitPrice":59.90,"reorderLevel":10,"categoryId":1,"supplierIds":[1]}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ProductService service;

    private static ProductResponse product(long id, long version) {
        return new ProductResponse(id, "ELE-1099", "Webcam", null, new BigDecimal("59.90"), 10, ProductStatus.ACTIVE,
                1L, "Electronics", List.of(new ProductResponse.SupplierRef(1L, "SUP-ACME", "Acme")), version,
                Instant.parse("2026-12-09T10:00:00Z"), Instant.parse("2026-12-09T10:00:00Z"), "system", "system");
    }

    @Test
    void searchBindsEveryQueryParameterAndThePageable() throws Exception {
        when(service.search(any(), any())).thenReturn(new PageResponse<>(List.of(product(1, 0)), 1, 5, 6, 2, false, true));

        mvc.perform(get(BASE).param("name", "cam").param("categoryId", "1").param("supplierId", "2")
                        .param("warehouseId", "3").param("status", "ACTIVE").param("minPrice", "10")
                        .param("maxPrice", "99.5").param("lowStock", "true")
                        .param("page", "1").param("size", "5").param("sort", "unitPrice,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(header().exists(CorrelationIdFilter.HEADER))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        ArgumentCaptor<ProductSearchCriteria> criteria = ArgumentCaptor.forClass(ProductSearchCriteria.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).search(criteria.capture(), pageable.capture());
        assertThatCriteria(criteria.getValue(), new ProductSearchCriteria("cam", 1L, 2L, 3L, ProductStatus.ACTIVE,
                new BigDecimal("10"), new BigDecimal("99.5"), true));
        org.assertj.core.api.Assertions.assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(pageable.getValue().getSort().getOrderFor("unitPrice"))
                .isEqualTo(Sort.Order.desc("unitPrice"));
    }

    private static void assertThatCriteria(ProductSearchCriteria actual, ProductSearchCriteria expected) {
        org.assertj.core.api.Assertions.assertThat(actual).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
    }

    @Test
    void invalidEnumOrParameterGives400() throws Exception {
        mvc.perform(get(BASE).param("status", "SOLD_OUT"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get(BASE).param("minPrice", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("minPrice"));
        verifyNoInteractions(service);
    }

    @Test
    void matrixVariablesAreBound() throws Exception {
        when(service.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mvc.perform(get(BASE + "/by-status/DISCONTINUED;categoryId=2;minPrice=5;maxPrice=50"))
                .andExpect(status().isOk());

        ArgumentCaptor<ProductSearchCriteria> criteria = ArgumentCaptor.forClass(ProductSearchCriteria.class);
        verify(service).search(criteria.capture(), any());
        assertThatCriteria(criteria.getValue(), new ProductSearchCriteria(null, 2L, null, null,
                ProductStatus.DISCONTINUED, new BigDecimal("5"), new BigDecimal("50"), false));
    }

    @Test
    void getReturnsETagAndHonoursIfNoneMatch() throws Exception {
        when(service.get(1L)).thenReturn(product(1, 3));

        mvc.perform(get(BASE + "/1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"3\""))
                .andExpect(jsonPath("$.suppliers[0].code").value("SUP-ACME"));
        mvc.perform(get(BASE + "/1").header(HttpHeaders.IF_NONE_MATCH, "\"3\""))
                .andExpect(status().isNotModified())
                .andExpect(content().string(""));
    }

    @Test
    void unknownIdIsAProblemDetail404() throws Exception {
        when(service.get(9L)).thenThrow(new ResourceNotFoundException("Product", 9L));

        mvc.perform(get(BASE + "/9").header(CorrelationIdFilter.HEADER, "test-123"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:problem-type:not-found"))
                .andExpect(jsonPath("$.correlationId").value("test-123"))
                .andExpect(header().string(CorrelationIdFilter.HEADER, "test-123"));
    }

    @Test
    void headAndOptions() throws Exception {
        when(service.existsBySku("ELE-1001")).thenReturn(true);

        mvc.perform(head(BASE + "/sku/ELE-1001")).andExpect(status().isOk());
        mvc.perform(head(BASE + "/sku/ELE-9999")).andExpect(status().isNotFound());
        mvc.perform(options(BASE))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.ALLOW, "GET,HEAD,POST,OPTIONS"));
    }

    @Test
    void createAnswers201WithLocationAndETag() throws Exception {
        when(service.create(any())).thenReturn(product(1001, 0));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/products/1001"))
                .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                .andExpect(jsonPath("$.id").value(1001));
    }

    @Test
    void createValidatesTheBody() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"sku\":\"x\",\"unitPrice\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:problem-type:validation-error"))
                .andExpect(jsonPath("$.errors", hasSize(5)))
                .andExpect(jsonPath("$.errors[0].field").value("categoryId"));
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE).contentType(MediaType.TEXT_PLAIN).content(VALID))
                .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(service);
    }

    @Test
    void businessErrorsMapToStatusCodes() throws Exception {
        when(service.create(any())).thenThrow(new ConflictException("SKU 'ELE-1099' already exists"))
                .thenThrow(new InvalidReferenceException("categoryId", 9))
                .thenThrow(new CannotAcquireLockException("busy"))
                .thenThrow(new IllegalStateException("secret internals"));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("SKU 'ELE-1099' already exists"));
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("urn:problem-type:lock-timeout"));
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail", org.hamcrest.Matchers.not(containsString("secret"))));
    }

    @Test
    void bulkCreateValidatesEachElement() throws Exception {
        mvc.perform(post(BASE + "/bulk").contentType(MediaType.APPLICATION_JSON).content("[" + VALID + ",{\"sku\":\"bad\"}]"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/bulk").contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isBadRequest());

        when(service.bulkCreate(anyList())).thenReturn(List.of(product(1001, 0)));
        mvc.perform(post(BASE + "/bulk").contentType(MediaType.APPLICATION_JSON).content("[" + VALID + "]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void putAndPatchPassIfMatchAndReturnTheNewETag() throws Exception {
        when(service.update(eq(1L), any(ProductRequest.class), eq("\"0\""))).thenReturn(product(1, 1));
        when(service.patch(eq(1L), any(ProductPatchRequest.class), isNull())).thenReturn(product(1, 2));

        mvc.perform(put(BASE + "/1").header(HttpHeaders.IF_MATCH, "\"0\"").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, "\"1\""));
        mvc.perform(patch(BASE + "/1").contentType("application/merge-patch+json").content("{\"unitPrice\":61}"))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, "\"2\""));
        mvc.perform(patch(BASE + "/1").contentType(MediaType.APPLICATION_JSON).content("{\"unitPrice\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staleVersionsGive412Or409() throws Exception {
        when(service.patch(eq(1L), any(), any())).thenThrow(new PreconditionFailedException(0, 2))
                .thenThrow(new ObjectOptimisticLockingFailureException("Product", 1L));

        mvc.perform(patch(BASE + "/1").header(HttpHeaders.IF_MATCH, "\"0\"").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(patch(BASE + "/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:problem-type:concurrent-modification"));
    }

    @Test
    void deleteAndSupplierLinks() throws Exception {
        when(service.linkSupplier(1L, 3L)).thenReturn(true).thenReturn(false);

        mvc.perform(delete(BASE + "/1").header(HttpHeaders.IF_MATCH, "\"4\"")).andExpect(status().isNoContent());
        verify(service).delete(1L, "\"4\"");
        mvc.perform(put(BASE + "/1/suppliers/3")).andExpect(status().isCreated());
        mvc.perform(put(BASE + "/1/suppliers/3")).andExpect(status().isNoContent());
        mvc.perform(delete(BASE + "/1/suppliers/3")).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/1/suppliers")).andExpect(status().isOk());
        mvc.perform(get(BASE + "/1/stock")).andExpect(status().isOk());
    }

    @Test
    void bulkUpdatesValidateTheirBodies() throws Exception {
        when(service.adjustPrices(any())).thenReturn(new BulkOperationResponse("price-adjustment", 2));
        when(service.changeStatus(any())).thenReturn(new BulkOperationResponse("status-change", 1));

        mvc.perform(patch(BASE + "/prices").contentType(MediaType.APPLICATION_JSON).content("{\"percentage\":10}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.affected").value(2));
        mvc.perform(patch(BASE + "/prices").contentType(MediaType.APPLICATION_JSON).content("{\"percentage\":-95}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(BASE + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productIds\":[1],\"status\":\"DISCONTINUED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operation").value("status-change"));
        mvc.perform(patch(BASE + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"productIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void csvExportAndImport() throws Exception {
        when(service.exportCsv(any(), any())).thenReturn("id,sku\r\n1,ELE-1001\r\n");
        when(service.importCsv(any(InputStream.class))).thenReturn(new BulkOperationResponse("csv-import", 2));

        mvc.perform(get(BASE + "/export").param("status", "ACTIVE").accept("text/csv"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"products.csv\""))
                .andExpect(content().string(containsString("ELE-1001")));

        MockMultipartFile file = new MockMultipartFile("file", "p.csv", "text/csv",
                "sku,name,unitPrice,reorderLevel,categoryId\nOFF-2100,Pen,1,1,2\n".getBytes());
        mvc.perform(multipart(BASE + "/import").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.affected").value(2));
        mvc.perform(multipart(BASE + "/import").file(new MockMultipartFile("file", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:problem-type:invalid-request"));
    }
}

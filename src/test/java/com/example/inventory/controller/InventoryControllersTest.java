package com.example.inventory.controller;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.inventory.dto.PageResponse;
import com.example.inventory.dto.StockItemResponse;
import com.example.inventory.dto.StockMovementFilter;
import com.example.inventory.dto.StockMovementResponse;
import com.example.inventory.dto.StockReceiveRequest;
import com.example.inventory.entity.MovementType;
import com.example.inventory.exception.InsufficientStockException;
import com.example.inventory.exception.PreconditionRequiredException;
import com.example.inventory.service.InventoryService;
import com.example.inventory.service.ReportService;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web slice test of the stock controllers ({@link InventoryController}, {@link StockItemController},
 * {@link StockMovementController}) and {@link ReportController}, with the services mocked.
 */
@WebMvcTest({InventoryController.class, StockItemController.class, StockMovementController.class,
        ReportController.class})
class InventoryControllersTest {

    private static final String RECEIPT = "{\"productId\":1,\"warehouseId\":1,\"quantity\":5,\"reference\":\"PO-1\"}";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private InventoryService inventory;
    @MockitoBean
    private ReportService reports;

    private static StockMovementResponse movement(long id, MovementType type) {
        return new StockMovementResponse(id, type, 1L, "ELE-1001", null, 1L, 5, "PO-1", null, "alice",
                Instant.parse("2026-12-09T10:00:00Z"));
    }

    @Test
    void receiptAnswers201WithTheMovementLocationAndPassesTheOperatorHeader() throws Exception {
        when(inventory.receive(any(StockReceiveRequest.class), eq("alice"))).thenReturn(movement(1001, MovementType.IN));

        mvc.perform(post(ApiPaths.INVENTORY + "/receipts").header("X-Operator", "alice")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEIPT))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/stock-movements/1001"))
                .andExpect(jsonPath("$.type").value("IN"));
    }

    @Test
    void operatorHeaderIsLimitedTo100Characters() throws Exception {
        mvc.perform(post(ApiPaths.INVENTORY + "/receipts").header("X-Operator", "x".repeat(101))
                        .contentType(MediaType.APPLICATION_JSON).content(RECEIPT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("operator"));
        verifyNoInteractions(inventory);
    }

    @Test
    void batchIssueAndTransfer() throws Exception {
        when(inventory.receiveAll(anyList(), isNull())).thenReturn(List.of(movement(1, MovementType.IN), movement(2, MovementType.IN)));
        when(inventory.issue(any(), isNull())).thenThrow(new InsufficientStockException("Only 0 unit(s) available, 5 requested"));
        when(inventory.transfer(any(), isNull())).thenReturn(movement(3, MovementType.TRANSFER));

        mvc.perform(post(ApiPaths.INVENTORY + "/receipts/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + RECEIPT + "," + RECEIPT + "]"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(post(ApiPaths.INVENTORY + "/issues").contentType(MediaType.APPLICATION_JSON).content(RECEIPT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:problem-type:insufficient-stock"));
        mvc.perform(post(ApiPaths.INVENTORY + "/transfers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"fromWarehouseId\":1,\"toWarehouseId\":2,\"quantity\":5}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "http://localhost/api/v1/stock-movements/3"));
    }

    @Test
    void transferRejectsSameWarehouseAndBadQuantity() throws Exception {
        mvc.perform(post(ApiPaths.INVENTORY + "/transfers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"fromWarehouseId\":1,\"toWarehouseId\":1,\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(2)));
        verifyNoInteractions(inventory);
    }

    @Test
    void stockItemsAndAdjustment() throws Exception {
        StockItemResponse item = new StockItemResponse(1L, 1L, "ELE-1001", "Mouse", 1L, "WH-NORTH", 95, 2L,
                Instant.parse("2026-12-09T10:00:00Z"));
        when(inventory.stockItem(1L)).thenReturn(item);
        when(inventory.searchStock(1L, null, 10, true)).thenReturn(List.of(item));
        when(inventory.adjust(eq(1L), any(), isNull(), isNull()))
                .thenThrow(new PreconditionRequiredException("If-Match required"));
        when(inventory.adjust(eq(1L), any(), eq("\"1\""), isNull())).thenReturn(item);

        mvc.perform(get(ApiPaths.STOCK_ITEMS).param("productId", "1").param("minQuantity", "10").param("belowReorder", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].warehouseCode").value("WH-NORTH"));
        mvc.perform(get(ApiPaths.STOCK_ITEMS + "/1"))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, "\"2\""));
        String count = "{\"quantity\":95,\"reason\":\"count\"}";
        mvc.perform(put(ApiPaths.STOCK_ITEMS + "/1/quantity").contentType(MediaType.APPLICATION_JSON).content(count))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(put(ApiPaths.STOCK_ITEMS + "/1/quantity").header(HttpHeaders.IF_MATCH, "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON).content(count))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, "\"2\""));
        mvc.perform(put(ApiPaths.STOCK_ITEMS + "/1/quantity").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":-1,\"reason\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors", hasSize(2)));
    }

    @Test
    void movementsParseIsoInstantsAndPurgeRequiresBefore() throws Exception {
        when(inventory.movements(any(), any())).thenReturn(new PageResponse<>(List.of(movement(1, MovementType.IN)),
                0, 20, 1, 1, true, true));
        when(inventory.movement(1L)).thenReturn(movement(1, MovementType.IN));
        when(inventory.purgeMovements(Instant.parse("2025-01-01T00:00:00Z"))).thenReturn(4);

        mvc.perform(get(ApiPaths.STOCK_MOVEMENTS).param("warehouseId", "1").param("type", "IN")
                        .param("from", "2026-12-01T00:00:00Z").param("to", "2026-12-31T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].performedBy").value("alice"));
        ArgumentCaptor<StockMovementFilter> filter = ArgumentCaptor.forClass(StockMovementFilter.class);
        verify(inventory).movements(filter.capture(), any());
        Assertions.assertThat(filter.getValue()).isEqualTo(new StockMovementFilter(null, 1L, MovementType.IN,
                Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-31T00:00:00Z")));

        mvc.perform(get(ApiPaths.STOCK_MOVEMENTS + "/1")).andExpect(status().isOk());
        mvc.perform(get(ApiPaths.STOCK_MOVEMENTS).param("from", "yesterday")).andExpect(status().isBadRequest());
        mvc.perform(delete(ApiPaths.STOCK_MOVEMENTS).param("before", "2025-01-01T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.affected").value(4));
        mvc.perform(delete(ApiPaths.STOCK_MOVEMENTS)).andExpect(status().isBadRequest());
    }

    @Test
    void reportsValidateTheirParameters() throws Exception {
        mvc.perform(get(ApiPaths.REPORTS + "/top-products").param("limit", "0")).andExpect(status().isBadRequest());
        mvc.perform(get(ApiPaths.REPORTS + "/top-products")).andExpect(status().isOk());
        verify(reports).topByStockValue(5);
        mvc.perform(get(ApiPaths.REPORTS + "/category-summary").param("minProducts", "-1")).andExpect(status().isBadRequest());
        for (String report : List.of("stock-valuation", "category-summary", "low-stock", "out-of-stock", "movement-summary")) {
            mvc.perform(get(ApiPaths.REPORTS + "/" + report)).andExpect(status().isOk());
        }
    }
}

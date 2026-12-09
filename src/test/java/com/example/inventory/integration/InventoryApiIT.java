package com.example.inventory.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.inventory.dto.StockReceiveRequest;
import com.example.inventory.exception.InsufficientStockException;
import com.example.inventory.repository.StockItemRepository;
import com.example.inventory.service.InventoryService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * <b>End-to-end integration test</b>: {@code @SpringBootTest} starts the whole application (controllers,
 * services, repositories, Flyway, H2) and {@code @AutoConfigureMockMvc} sends real HTTP-like requests
 * through it. Nothing is mocked: real SQL, real transactions, real locks, real {@code @Version} increments.
 *
 * <p>Named {@code *IT}, so the <b>Maven Failsafe</b> plugin runs it in the {@code integration-test} phase of
 * {@code mvn verify} (unit and slice tests run earlier, in {@code test}, with Surefire).</p>
 *
 * <p>Tests share one database, so each creates its own data (unique SKUs and codes) instead of relying on
 * an order.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class InventoryApiIT {

    private static final String API = "/api/v1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private InventoryService inventory;
    @Autowired
    private StockItemRepository stock;

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private static MockHttpServletRequestBuilder jsonPost(String path, String content) {
        return post(API + path).contentType(MediaType.APPLICATION_JSON).content(content);
    }

    private static MockHttpServletRequestBuilder jsonPut(String path, String content) {
        return put(API + path).contentType(MediaType.APPLICATION_JSON).content(content);
    }

    private long create(String path, String content) throws Exception {
        return body(mvc.perform(jsonPost(path, content)).andExpect(status().isCreated()).andReturn()).get("id").asLong();
    }

    @Test
    void masterDataLifecycle() throws Exception {
        // category: create, duplicate, read, update with ETag, nested products, delete
        long cat = create("/categories", "{\"name\":\"IT Networking\",\"description\":\"Switches\"}");
        assertThat(cat).isGreaterThan(1000);
        mvc.perform(jsonPost("/categories", "{\"name\":\"it networking\"}")).andExpect(status().isConflict());
        mvc.perform(get(API + "/categories/" + cat))
                .andExpect(header().string(HttpHeaders.ETAG, "\"0\"")).andExpect(jsonPath("$.productCount").value(0));
        mvc.perform(jsonPut("/categories/" + cat, "{\"name\":\"IT Networking 2\"}").header(HttpHeaders.IF_MATCH, "\"7\""))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(jsonPut("/categories/" + cat, "{\"name\":\"IT Networking 2\"}").header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, "\"1\""));
        mvc.perform(jsonPut("/categories/" + cat, "{\"name\":\"Electronics\"}")).andExpect(status().isConflict());
        mvc.perform(get(API + "/categories").param("sort", "name,desc").param("size", "2"))
                .andExpect(jsonPath("$.content", hasSize(2))).andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(4)));
        mvc.perform(get(API + "/categories/1/products").param("size", "2"))
                .andExpect(jsonPath("$.content[0].sku").value("ELE-1001"));
        mvc.perform(get(API + "/categories/999/products")).andExpect(status().isNotFound());
        mvc.perform(delete(API + "/categories/1")).andExpect(status().isConflict());
        mvc.perform(delete(API + "/categories/" + cat)).andExpect(status().isNoContent());
        mvc.perform(get(API + "/categories/" + cat)).andExpect(status().isNotFound());

        // supplier: create, filters, PUT, PATCH (merge-patch), nested products, delete rules
        long sup = create("/suppliers", "{\"code\":\"SUP-ITEST\",\"name\":\"IT Supplier\",\"email\":\"it@example.com\"}");
        mvc.perform(jsonPost("/suppliers", "{\"code\":\"SUP-ITEST\",\"name\":\"Dup\"}")).andExpect(status().isConflict());
        mvc.perform(get(API + "/suppliers").param("name", "it supp")).andExpect(jsonPath("$.content[0].code").value("SUP-ITEST"));
        mvc.perform(get(API + "/suppliers").param("active", "false")).andExpect(jsonPath("$.content[0].code").value("SUP-INITECH"));
        mvc.perform(get(API + "/suppliers")).andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(4)));
        mvc.perform(jsonPut("/suppliers/" + sup, "{\"code\":\"SUP-ACME\",\"name\":\"Clash\"}")).andExpect(status().isConflict());
        mvc.perform(jsonPut("/suppliers/" + sup, "{\"code\":\"SUP-ITEST2\",\"name\":\"Renamed\",\"active\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("SUP-ITEST2"));
        mvc.perform(patch(API + "/suppliers/" + sup).contentType("application/merge-patch+json")
                        .content("{\"active\":false,\"phone\":\"+91 33 5555\",\"email\":\"new@example.com\",\"name\":\"Patched\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.name").value("Patched")).andExpect(header().string(HttpHeaders.ETAG, "\"2\""));
        mvc.perform(get(API + "/suppliers/" + sup)).andExpect(jsonPath("$.phone").value("+91 33 5555"));
        mvc.perform(get(API + "/suppliers/2/products")).andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(4))));
        mvc.perform(delete(API + "/suppliers/1")).andExpect(status().isConflict());
        mvc.perform(delete(API + "/suppliers/" + sup)).andExpect(status().isNoContent());
        mvc.perform(get(API + "/suppliers/" + sup)).andExpect(status().isNotFound());

        // warehouse: create, list by city, update rules, nested stock, delete rules
        long wh = create("/warehouses", "{\"code\":\"WH-ITEST\",\"name\":\"IT Store\",\"city\":\"Pune\",\"capacity\":50}");
        mvc.perform(jsonPost("/warehouses", "{\"code\":\"WH-ITEST\",\"name\":\"x\",\"city\":\"x\",\"capacity\":1}"))
                .andExpect(status().isConflict());
        mvc.perform(get(API + "/warehouses").param("city", "pune")).andExpect(jsonPath("$[0].code").value("WH-ITEST"));
        mvc.perform(get(API + "/warehouses")).andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(4))));
        mvc.perform(jsonPut("/warehouses/" + wh, "{\"code\":\"WH-NORTH\",\"name\":\"x\",\"city\":\"x\",\"capacity\":10}"))
                .andExpect(status().isConflict());
        mvc.perform(jsonPut("/warehouses/1", "{\"code\":\"WH-NORTH\",\"name\":\"North\",\"city\":\"Kolkata\",\"capacity\":10}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("below")));
        mvc.perform(jsonPut("/warehouses/" + wh, "{\"code\":\"WH-ITEST\",\"name\":\"IT Store\",\"city\":\"Pune\",\"capacity\":60}")
                        .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.capacity").value(60));
        mvc.perform(get(API + "/warehouses/" + wh)).andExpect(header().string(HttpHeaders.ETAG, "\"1\""));
        mvc.perform(get(API + "/warehouses/2/stock").param("belowReorder", "true")).andExpect(jsonPath("$", hasSize(3)));
        mvc.perform(get(API + "/warehouses/999/stock")).andExpect(status().isNotFound());
        mvc.perform(delete(API + "/warehouses/1")).andExpect(status().isConflict());
        mvc.perform(delete(API + "/warehouses/" + wh)).andExpect(status().isNoContent());
    }

    @Test
    void productAndStockLifecycle() throws Exception {
        long wh = create("/warehouses", "{\"code\":\"WH-FLOW\",\"name\":\"Flow\",\"city\":\"Delhi\",\"capacity\":100}");

        // create product with suppliers -> 201, Location, ETag "0"
        MvcResult created = mvc.perform(jsonPost("/products", """
                        {"sku":"ITT-0001","name":"Patch Cable","unitPrice":4.99,"reorderLevel":30,"categoryId":1,"supplierIds":[1,2]}
                        """))
                .andExpect(status().isCreated()).andExpect(header().string(HttpHeaders.ETAG, "\"0\"")).andReturn();
        long id = body(created).get("id").asLong();
        assertThat(created.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith("/api/v1/products/" + id);
        mvc.perform(jsonPost("/products", "{\"sku\":\"ITT-0002\",\"name\":\"x\",\"unitPrice\":1,\"reorderLevel\":1,\"categoryId\":999}"))
                .andExpect(status().isUnprocessableEntity());

        // supplier sub-resource of the many-to-many
        mvc.perform(get(API + "/products/" + id + "/suppliers")).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(put(API + "/products/" + id + "/suppliers/3")).andExpect(status().isCreated());
        mvc.perform(put(API + "/products/" + id + "/suppliers/3")).andExpect(status().isNoContent());
        mvc.perform(delete(API + "/products/" + id + "/suppliers/1")).andExpect(status().isNoContent());
        mvc.perform(get(API + "/products/" + id)).andExpect(jsonPath("$.suppliers[*].code").value(
                org.hamcrest.Matchers.contains("SUP-GLOBEX", "SUP-INITECH")));

        // full update, partial update, conditional GET
        String etag = mvc.perform(get(API + "/products/" + id)).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        mvc.perform(jsonPut("/products/" + id, """
                        {"sku":"ITT-0001","name":"Patch Cable Cat6","unitPrice":5.49,"reorderLevel":30,"categoryId":1,"supplierIds":[2]}
                        """).header(HttpHeaders.IF_MATCH, etag))
                .andExpect(status().isOk()).andExpect(jsonPath("$.suppliers", hasSize(1)));
        mvc.perform(patch(API + "/products/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reorderLevel\":40,\"categoryId\":2,\"name\":\"Cable\",\"description\":\"d\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoryName").value("Office Supplies"));
        String current = mvc.perform(get(API + "/products/" + id)).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        mvc.perform(get(API + "/products/" + id).header(HttpHeaders.IF_NONE_MATCH, current)).andExpect(status().isNotModified());

        // receive (creates the stock row) -> Location of the movement
        MvcResult receipt = mvc.perform(jsonPost("/inventory/receipts",
                        "{\"productId\":%d,\"warehouseId\":%d,\"quantity\":60,\"reference\":\"PO-IT\"}".formatted(id, wh))
                        .header("X-Operator", "it-user"))
                .andExpect(status().isCreated()).andReturn();
        long movementId = body(receipt).get("id").asLong();
        assertThat(receipt.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith("/api/v1/stock-movements/" + movementId);
        mvc.perform(get(API + "/stock-movements/" + movementId)).andExpect(jsonPath("$.performedBy").value("it-user"));

        // capacity check (100), issue, insufficient stock, transfer to WH-NORTH
        mvc.perform(jsonPost("/inventory/receipts", "{\"productId\":%d,\"warehouseId\":%d,\"quantity\":41}".formatted(id, wh)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("urn:problem-type:insufficient-stock"));
        mvc.perform(jsonPost("/inventory/issues", "{\"productId\":%d,\"warehouseId\":%d,\"quantity\":10}".formatted(id, wh)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.type").value("OUT"));
        mvc.perform(jsonPost("/inventory/issues", "{\"productId\":%d,\"warehouseId\":%d,\"quantity\":51}".formatted(id, wh)))
                .andExpect(status().isConflict());
        mvc.perform(jsonPost("/inventory/transfers",
                        "{\"productId\":%d,\"fromWarehouseId\":%d,\"toWarehouseId\":1,\"quantity\":20}".formatted(id, wh)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.type").value("TRANSFER"));
        mvc.perform(jsonPost("/inventory/receipts/batch", "[{\"productId\":%d,\"warehouseId\":%d,\"quantity\":1},{\"productId\":%d,\"warehouseId\":%d,\"quantity\":2}]"
                        .formatted(id, wh, id, wh)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$", hasSize(2)));

        MvcResult levels = mvc.perform(get(API + "/products/" + id + "/stock")).andExpect(jsonPath("$", hasSize(2))).andReturn();
        JsonNode atFlow = body(levels).get(0);   // ordered by warehouse code: WH-FLOW, WH-NORTH
        assertThat(atFlow.get("warehouseCode").asText()).isEqualTo("WH-FLOW");
        assertThat(atFlow.get("quantity").asInt()).isEqualTo(33);   // 60 - 10 - 20 + 1 + 2

        // optimistic-locking adjustment: 428 without If-Match, 412 with a stale one, 200 with the current one
        long itemId = atFlow.get("id").asLong();
        String itemTag = mvc.perform(get(API + "/stock-items/" + itemId)).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        String count = "{\"quantity\":30,\"reason\":\"Cycle count\"}";
        mvc.perform(jsonPut("/stock-items/" + itemId + "/quantity", count)).andExpect(status().isPreconditionRequired());
        mvc.perform(jsonPut("/stock-items/" + itemId + "/quantity", count).header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(jsonPut("/stock-items/" + itemId + "/quantity", count).header(HttpHeaders.IF_MATCH, itemTag))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(30));
        mvc.perform(get(API + "/stock-movements").param("productId", String.valueOf(id)).param("type", "ADJUSTMENT"))
                .andExpect(jsonPath("$.content[0].quantity").value(-3))
                .andExpect(jsonPath("$.content[0].fromWarehouseId").value(wh));
        mvc.perform(get(API + "/stock-movements").param("warehouseId", String.valueOf(wh)).param("sort", "id,asc"))
                .andExpect(jsonPath("$.totalElements").value(6));
        mvc.perform(get(API + "/stock-items").param("productId", String.valueOf(id)).param("minQuantity", "1"))
                .andExpect(jsonPath("$", hasSize(2)));

        // a product with history cannot be deleted; a fresh one can
        mvc.perform(delete(API + "/products/" + id)).andExpect(status().isConflict());
        long fresh = create("/products", "{\"sku\":\"ITT-0003\",\"name\":\"Temp\",\"unitPrice\":1,\"reorderLevel\":0,\"categoryId\":1,\"supplierIds\":[1]}");
        mvc.perform(delete(API + "/products/" + fresh).header(HttpHeaders.IF_MATCH, "\"0\"")).andExpect(status().isNoContent());
        mvc.perform(get(API + "/products/" + fresh)).andExpect(status().isNotFound());

        // discontinued products cannot be received
        mvc.perform(patch(API + "/products/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productIds\":[%d],\"status\":\"DISCONTINUED\"}".formatted(id)))
                .andExpect(jsonPath("$.affected").value(1));
        mvc.perform(jsonPost("/inventory/receipts", "{\"productId\":%d,\"warehouseId\":%d,\"quantity\":1}".formatted(id, wh)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("DISCONTINUED")));
    }

    @Test
    void bulkOperationsCsvAndSearch() throws Exception {
        mvc.perform(jsonPost("/products/bulk", """
                        [{"sku":"BLK-0001","name":"Bulk One","unitPrice":10.00,"reorderLevel":1,"categoryId":3},
                         {"sku":"BLK-0002","name":"Bulk Two","unitPrice":20.00,"reorderLevel":1,"categoryId":3,"supplierIds":[1]}]
                        """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(jsonPost("/products/bulk", "[{\"sku\":\"BLK-0001\",\"name\":\"Again\",\"unitPrice\":1,\"reorderLevel\":1,\"categoryId\":3}]"))
                .andExpect(status().isConflict());

        MockMultipartFile csv = new MockMultipartFile("file", "import.csv", "text/csv",
                "sku,name,unitPrice,reorderLevel,categoryId\nCSV-0001,\"Desk Lamp, LED\",19.99,5,3\nCSV-0002,=1+1,2.50,1,3\n"
                        .getBytes());
        mvc.perform(multipart(API + "/products/import").file(csv))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.affected").value(2));

        // CriteriaUpdate: +10 % on the Furniture category (ACTIVE products only)
        mvc.perform(patch(API + "/products/prices").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":3,\"percentage\":10}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.affected", greaterThanOrEqualTo(6)));
        mvc.perform(get(API + "/products").param("name", "bulk one"))
                .andExpect(jsonPath("$.content[0].unitPrice").value(11.0));

        mvc.perform(get(API + "/products/export").param("categoryId", "3").param("sort", "sku,desc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"Desk Lamp, LED\"")))
                .andExpect(content().string(containsString(",'=1+1,")));

        mvc.perform(get(API + "/products").param("supplierId", "1").param("lowStock", "true").param("sort", "categoryName"))
                .andExpect(status().isOk());
        mvc.perform(get(API + "/products/by-status/ACTIVE;categoryId=3;minPrice=500"))
                .andExpect(jsonPath("$.content[0].sku").value("FUR-3002"));
        mvc.perform(get(API + "/products").param("sort", "nope")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/stock-movements").param("sort", "nope")).andExpect(status().isBadRequest());
    }

    @Test
    void reports() throws Exception {
        mvc.perform(get(API + "/reports/stock-valuation")).andExpect(jsonPath("$[0].warehouseCode").exists());
        mvc.perform(get(API + "/reports/category-summary").param("minProducts", "2")).andExpect(status().isOk());
        mvc.perform(get(API + "/reports/low-stock")).andExpect(status().isOk());
        mvc.perform(get(API + "/reports/out-of-stock")).andExpect(status().isOk());
        mvc.perform(get(API + "/reports/top-products").param("limit", "3")).andExpect(jsonPath("$", hasSize(3)));
        mvc.perform(get(API + "/reports/movement-summary")).andExpect(jsonPath("$[0].type").exists());
        mvc.perform(get(API + "/reports/movement-summary").param("from", "2026-12-02T00:00:00Z").param("to", "2026-12-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(API + "/stock-movements").param("before", "2000-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.affected").value(0));
        mvc.perform(delete(API + "/stock-movements").param("before", "2999-01-01T00:00:00Z")).andExpect(status().isConflict());
        mvc.perform(get("/actuator/health")).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api-spec/inventory-api.raml")).andExpect(status().isOk())
                .andExpect(content().string(containsString("#%RAML 1.0")));
    }

    /**
     * <b>Pessimistic locking under real concurrency.</b> 12 threads each try to issue 5 units from a row
     * holding 40. {@code SELECT ... FOR UPDATE} serialises them, so exactly 8 succeed, 4 get
     * "insufficient stock", and the row ends at 0: no lost update, no negative stock.
     */
    @Test
    void concurrentIssuesNeverOversell() throws Exception {
        long wh = create("/warehouses", "{\"code\":\"WH-RACE\",\"name\":\"Race\",\"city\":\"Goa\",\"capacity\":1000}");
        long product = create("/products", "{\"sku\":\"RCE-0001\",\"name\":\"Racer\",\"unitPrice\":1,\"reorderLevel\":0,\"categoryId\":1}");
        inventory.receive(new StockReceiveRequest(product, wh, 40, null, null), null);

        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            tasks.add(() -> {
                try {
                    inventory.issue(new StockReceiveRequest(product, wh, 5, null, null), "racer");
                    return true;
                } catch (InsufficientStockException e) {
                    return false;
                }
            });
        }
        int ok = 0;
        try {
            for (Future<Boolean> f : pool.invokeAll(tasks)) {
                ok += f.get() ? 1 : 0;
            }
        } finally {
            pool.shutdown();
        }

        assertThat(ok).isEqualTo(8);
        assertThat(stock.findByProductIdAndWarehouseId(product, wh)).get()
                .satisfies(item -> assertThat(item.getQuantity()).isZero());
    }
}

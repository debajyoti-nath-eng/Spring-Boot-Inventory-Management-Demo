package com.example.inventory.controller;

import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.report.CategorySummary;
import com.example.inventory.dto.report.LowStockProduct;
import com.example.inventory.dto.report.MovementSummary;
import com.example.inventory.dto.report.ProductStockValue;
import com.example.inventory.dto.report.WarehouseValuation;
import com.example.inventory.service.ReportService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/reports}: read-only aggregate reports. Each is backed by a different query technique
 * (Criteria API projections, GROUP BY / HAVING, subqueries, JPQL constructor expression, native SQL).
 */
@RestController
@RequestMapping(path = ApiPaths.REPORTS, produces = MediaType.APPLICATION_JSON_VALUE)
public class ReportController {

    private final ReportService service;

    /** @param service report service */
    public ReportController(ReportService service) {
        this.service = service;
    }

    /** @return units and value per warehouse */
    @GetMapping("/stock-valuation")
    public List<WarehouseValuation> stockValuation() {
        return service.stockValuation();
    }

    /**
     * @param minProducts only categories with at least this many products (default 1)
     * @return per-category statistics
     */
    @GetMapping("/category-summary")
    public List<CategorySummary> categorySummary(@RequestParam(defaultValue = "1") @PositiveOrZero long minProducts) {
        return service.categorySummary(minProducts);
    }

    /** @return ACTIVE products below their re-order level */
    @GetMapping("/low-stock")
    public List<LowStockProduct> lowStock() {
        return service.lowStock();
    }

    /** @return products without stock in any warehouse */
    @GetMapping("/out-of-stock")
    public List<ProductResponse> outOfStock() {
        return service.withoutStock();
    }

    /**
     * @param limit number of products, 1-50 (default 5)
     * @return products with the highest stock value
     */
    @GetMapping("/top-products")
    public List<ProductStockValue> topProducts(@RequestParam(defaultValue = "5") @Min(1) @Max(50) int limit) {
        return service.topByStockValue(limit);
    }

    /**
     * @param from optional inclusive start (default: 30 days ago)
     * @param to   optional exclusive end (default: now + 1 minute)
     * @return movements per type in the period
     */
    @GetMapping("/movement-summary")
    public List<MovementSummary> movementSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant end = to != null ? to : Instant.now().plus(Duration.ofMinutes(1));
        Instant start = from != null ? from : end.minus(Duration.ofDays(30));
        return service.movementSummary(start, end);
    }
}

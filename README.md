# Spring Boot Inventory Management Demo

A proof-of-concept **Inventory Management System** REST API built with Spring Boot. It is meant for
learning. It uses **every kind of Spring REST endpoint** and **every kind of database operation**, with a
focus on **Hibernate / JPA Criteria API** queries. The API is described by a standard **RAML 1.0**
specification, and that specification is validated against the implementation.

The JavaDoc labels each Spring, JPA or Hibernate feature where it is used. The
[Feature-to-file map](#feature-to-file-map) tells you which file to open for each one.

| | |
|---|---|
| Java | 17+ (built and tested with JDK 21) |
| Framework | Spring Boot 3.5.16 (Spring Framework 6.2, Spring Data JPA 3.5, Hibernate ORM 6.6) |
| Database | H2 in-memory by default; PostgreSQL profile (tested with PostgreSQL 18) |
| Schema | Flyway migrations, one DDL folder per database vendor |
| API contract | RAML 1.0 in [`src/main/resources/api`](src/main/resources/api/README.md), served at `/api-spec/inventory-api.raml` |
| Tests | JUnit 5, Mockito, RestAssured, Cucumber, `@WebMvcTest`, `@DataJpaTest`, `@SpringBootTest`; JaCoCo ≥ 80 % line coverage gate |
| Performance | Apache JMeter test plan for API load testing with HTML dashboard and JTL results |
| Build | Maven: compiler, Surefire, Failsafe, JaCoCo, license-maven-plugin, optional `security` profile |
| License | [Apache-2.0](LICENSE); third-party licenses in [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt) |

---

## Contents

1. [Quick start](#quick-start)
2. [Domain model](#domain-model)
3. [Architecture](#architecture)
4. [Feature-to-file map](#feature-to-file-map)
5. [API reference](#api-reference)
6. [curl examples](#curl-examples)
7. [Error responses](#error-responses)
8. [Database operations in detail](#database-operations-in-detail)
9. [RAML specification](#raml-specification)
10. [Running against PostgreSQL](#running-against-postgresql)
11. [Tests and coverage](#tests-and-coverage)
12. [Build, plugins and security scans](#build-plugins-and-security-scans)
13. [Suggested learning path](#suggested-learning-path)

---

## Quick start

Prerequisites: JDK 17 or newer and Maven 3.9+. You do not need to install a database.

```bash
git clone https://github.com/debajyoti-nath-eng/Spring-Boot-Inventory-Management-Demo.git
cd Spring-Boot-Inventory-Management-Demo
mvn spring-boot:run
```

If port 8080 is already in use (for example by Jenkins), choose another one:

```powershell
$env:SERVER_PORT=8090; mvn spring-boot:run
```

```bash
SERVER_PORT=8090 mvn spring-boot:run
```

| URL (default port 8080) | What |
|-----|------|
| http://localhost:8080/api/v1/products | Product search (seeded with sample data) |
| http://localhost:8080/api/v1/reports/stock-valuation | A report |
| http://localhost:8080/api-spec/inventory-api.raml | The RAML 1.0 contract, served by the app |
| http://localhost:8080/actuator/health | Health check |
| http://localhost:8080/actuator/info | Build information (artifact, version, time) |

Runnable jar: `mvn verify`, then `java -jar target/spring-boot-inventory-management-1.0.0-SNAPSHOT.jar`.

On start-up, Flyway creates the schema and seeds it with 3 categories, 3 suppliers, 3 warehouses,
8 products, 9 stock rows and 9 opening stock movements. Seed ids are below 1000. Ids that the
application generates start at 1001.

---

## Domain model

For business concepts, lifecycle workflows, and inventory rules, see the
[Business Overview](docs/business.md).

```
                    ┌──────────────┐
                    │   Category   │
                    └──────┬───────┘
                           │ 1
                           │ @OneToMany(mappedBy) / @ManyToOne(LAZY)
                           │ N
┌──────────────┐  N     M ┌▼─────────────┐ 1     N ┌──────────────┐ N     1 ┌──────────────┐
│   Supplier   ├──────────┤   Product    ├─────────┤  StockItem   ├─────────┤  Warehouse   │
└──────────────┘ @ManyToMany             │         │ qty per      │         └──────┬───────┘
          (join table product_supplier)  │         │ product+WH   │                │
                                         │ 1       └──────────────┘                │ from / to
                                         │ N                                       │ (nullable)
                                  ┌──────▼──────────────────────────────────────────▼─┐
                                  │ StockMovement  IN | OUT | TRANSFER | ADJUSTMENT    │
                                  └────────────────────────────────────────────────────┘
```

Every entity extends `AuditableEntity`, which adds `@Version` plus the `createdAt`, `updatedAt`,
`createdBy` and `lastModifiedBy` columns that Spring Data JPA auditing fills in.

| Entity | Table | Notes |
|--------|-------|-------|
| `Category` | `category` | unique name |
| `Supplier` | `supplier` | unique code `SUP-…`, active flag; inverse side of the many-to-many |
| `Warehouse` | `warehouse` | unique code `WH-…`, capacity (max total units), active flag |
| `Product` | `product`, `product_supplier` | unique SKU `AAA-9999`, unit price, re-order level, status `ACTIVE`/`DISCONTINUED`; owning side of the many-to-many |
| `StockItem` | `stock_item` | quantity of one product in one warehouse (unique pair, `CHECK quantity >= 0`) |
| `StockMovement` | `stock_movement` | journal of every stock change |

---

## Architecture

For the detailed component, data, runtime, and security boundaries, see the
[Architecture document](docs/architecture.md).

```
            HTTP (JSON, CSV, multipart)
                  │
┌─────────────────▼──────────────────┐  config/CorrelationIdFilter   X-Correlation-Id + MDC
│ Servlet filters                    │  config/SecurityHeadersFilter nosniff, frame options, CSP
├────────────────────────────────────┤
│ controller   @RestController       │  HTTP only: mapping, headers, status codes, validation trigger
│   ▲ DTOs (dto, dto/report)  errors │  exception/GlobalExceptionHandler (@RestControllerAdvice → ProblemDetail)
├───┼────────────────────────────────┤
│ service      @Service @Transactional│ business rules, transactions, locking, If-Match checks
│   │ mapper (entity → DTO)          │
├───┼────────────────────────────────┤
│ repository   JpaRepository         │  derived queries, @Query JPQL/native, @Modifying, @Lock, @EntityGraph
│              + XxxRepositoryCustom │  Criteria API (CriteriaBuilder/Query/Update/Delete) via EntityManager
│              + Specification       │  JpaSpecificationExecutor
├───┼────────────────────────────────┤
│ entity       @Entity               │  relationships, @Version, auditing, sequences
└───┼────────────────────────────────┘
    ▼
  H2 / PostgreSQL  (schema by Flyway: db/migration/{vendor} + db/migration/common)
```

Package layout (`src/main/java/com/example/inventory`):

| Package | Contents |
|---------|----------|
| `config` | `JpaConfig` (auditing), `WebConfig` (serves the RAML), `CorrelationIdFilter`, `SecurityHeadersFilter` |
| `controller` | 8 controllers + `ApiPaths` |
| `dto`, `dto/report` | request/response records with Bean Validation; report projections |
| `entity` | JPA entities and enums |
| `exception` | `GlobalExceptionHandler` and the business exceptions it maps |
| `mapper` | `InventoryMapper` (entity → DTO) |
| `repository` | Spring Data repositories, `*RepositoryCustom` + `*RepositoryImpl` (Criteria API), `StockMovementSpecifications` |
| `service` | `CategoryService`, `SupplierService`, `WarehouseService`, `ProductService`, `InventoryService`, `ReportService` |
| `util` | `ETags`, `CsvSupport`, `LogSanitizer` |

---

## Feature-to-file map

### Spring Web MVC (REST endpoints)

| Feature | Where |
|---------|-------|
| `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | every controller; most complete: [`ProductController`](src/main/java/com/example/inventory/controller/ProductController.java) |
| Explicit `HEAD` (`@RequestMapping(method = HEAD)`) | `ProductController#skuExists` – `HEAD /products/sku/{sku}` |
| Explicit `OPTIONS` with an `Allow` header | `ProductController#options` – `OPTIONS /products` |
| `@PathVariable` | every `/{id}` endpoint; two of them in `/products/{id}/suppliers/{supplierId}` |
| `@RequestParam` (optional, defaults, enum and `BigDecimal` conversion, ISO dates) | `ProductController#search`, `StockMovementController#list` (`@DateTimeFormat`) |
| `@RequestHeader` | `If-Match`, `If-None-Match`, `X-Operator` in `ProductController`, `InventoryController`, `StockItemController` |
| `@RequestBody` + `@Valid` | every POST/PUT/PATCH; `List<@Valid …>` in `/products/bulk` and `/inventory/receipts/batch` |
| `@MatrixVariable` | `ProductController#byStatus` – `/products/by-status/ACTIVE;categoryId=1;minPrice=10` |
| `ResponseEntity` + `201 Created` + `Location` | `create` methods; `InventoryController#created` (Location of the new movement) |
| `ETag` / `304 Not Modified` / `412` / `428` | [`util/ETags`](src/main/java/com/example/inventory/util/ETags.java), `ProductController#get`, `StockItemController#adjust` |
| Paging and sorting (`Pageable`, `@PageableDefault`) | `CategoryController`, `SupplierController`, `ProductController`, `StockMovementController` |
| Nested resources | `/categories/{id}/products`, `/suppliers/{id}/products`, `/warehouses/{id}/stock`, `/products/{id}/suppliers`, `/products/{id}/stock` |
| Bulk endpoints | `POST /products/bulk`, `PATCH /products/prices`, `PATCH /products/status`, `POST /inventory/receipts/batch`, `DELETE /stock-movements?before=` |
| Business actions | [`InventoryController`](src/main/java/com/example/inventory/controller/InventoryController.java): receipts, issues, transfers; `PUT /stock-items/{id}/quantity` |
| Reports | [`ReportController`](src/main/java/com/example/inventory/controller/ReportController.java) |
| File download (CSV, `Content-Disposition`) | `ProductController#exportCsv`; escaping and formula-injection guard in `util/CsvSupport` |
| File upload (`multipart/form-data`, `MultipartFile`) | `ProductController#importCsv` |
| `application/merge-patch+json` | `PATCH /suppliers/{id}`, `PATCH /products/{id}` |
| `@RestControllerAdvice` + RFC 9457 `ProblemDetail` | [`GlobalExceptionHandler`](src/main/java/com/example/inventory/exception/GlobalExceptionHandler.java) |
| Bean Validation: field constraints, cross-field `@AssertTrue`, parameter constraints | `dto/*Request`, `StockTransferRequest#isDistinctWarehouses`, `@Size`/`@Min` on controller parameters |
| Programmatic validation (`Validator`) | `ProductService#parseRow` (CSV rows) |
| Servlet filters | `CorrelationIdFilter`, `SecurityHeadersFilter` |
| Static resources (`WebMvcConfigurer`) | `WebConfig` – serves the RAML at `/api-spec/**` |

### Spring Data JPA / Hibernate

| Feature | Where |
|---------|-------|
| `@ManyToOne(LAZY)`, `@OneToMany(mappedBy)`, `@ManyToMany` + `@JoinTable`, helper methods for both sides | [`entity/Product`](src/main/java/com/example/inventory/entity/Product.java), `Category`, `Supplier`, `StockItem` |
| `@MappedSuperclass`, auditing, `@Version` | [`entity/AuditableEntity`](src/main/java/com/example/inventory/entity/AuditableEntity.java), `config/JpaConfig` |
| `@SequenceGenerator` (enables JDBC batching) | every entity; sequences in `V1__create_schema.sql` |
| CRUD (`save`, `findById`, `delete`, `saveAndFlush`, `saveAll`) | services |
| Derived queries (`findBy…`, `existsBy…`, `countBy…`, `…OrderBy…`) | every repository interface |
| `@Query` JPQL, joins across the many-to-many | `SupplierRepository#findByProductId`, `ProductRepository#findBySupplierId` |
| `@Query` JPQL constructor expression (`select new …`) | `StockItemRepository#topByStockValue` |
| `@Query(nativeQuery = true)` + interface projection | `StockMovementRepository#movementTotals` |
| `@Modifying` JPQL bulk UPDATE | `ProductRepository#updateStatus` |
| `@EntityGraph` (fetch join without JPQL) | `ProductRepository#findByCategoryId`, `StockItemRepository`, `StockMovementRepository#findAll` |
| `@Lock(PESSIMISTIC_WRITE)` + lock-timeout hint | `StockItemRepository#findForUpdate`, `WarehouseRepository#findWithLockById` |
| Optimistic locking (`@Version`, `ObjectOptimisticLockingFailureException`) | `InventoryService#adjust`, `StockRepositoryTest#staleVersionIsRejectedByOptimisticLocking` |
| `Specification` + `JpaSpecificationExecutor` | [`StockMovementSpecifications`](src/main/java/com/example/inventory/repository/StockMovementSpecifications.java) |
| Custom repository fragments (`XxxRepositoryCustom` + `XxxRepositoryImpl` + `EntityManager`) | `ProductRepositoryImpl`, `StockItemRepositoryImpl`, `StockMovementRepositoryImpl` |
| `@Transactional` (read-only by default, isolation level, rollback on exception) | every service; `InventoryService#receive` sets `Isolation.READ_COMMITTED` |
| JDBC batching: `saveAll`, and manual `persist` + `flush`/`clear` | `ProductService#bulkCreate`, `ProductRepositoryImpl#persistInBatches`; `hibernate.jdbc.batch_size` in `application.yml` |

### Criteria API (Hibernate / JPA)

| Feature | Where |
|---------|-------|
| `CriteriaBuilder`, `CriteriaQuery`, `Root`, dynamic `Predicate` list | `ProductRepositoryImpl#search` / `#predicates` |
| `like` with escaped wildcards, `lower`, `equal`, `ge`/`le`, `and` | `ProductRepositoryImpl#predicates` |
| `Join` (inner) across a many-to-many + `distinct` | supplier filter in `ProductRepositoryImpl#predicates` |
| Fetch joins (`root.fetch`), including a `Fetch` used as a `Join` | `ProductRepositoryImpl#findDetailedById`, `StockItemRepositoryImpl#search` |
| `Order` built from Spring `Sort` (allow-listed properties) | `ProductRepositoryImpl#orders` |
| Paging (`setFirstResult`/`setMaxResults`) + separate `count` query + `PageableExecutionUtils` | `ProductRepositoryImpl#search` / `#count` |
| `EXISTS` / `NOT EXISTS` subqueries | warehouse filter; `ProductRepositoryImpl#findWithoutStock` |
| Correlated scalar subquery (`coalesce(sum(...))`) | low-stock filter, `ProductRepositoryImpl#totalQuantitySubquery` |
| Aggregates, `groupBy`, `having`, `Tuple` + `multiselect` + aliases | `ProductRepositoryImpl#categorySummary` |
| DTO projection with `cb.construct`, `LEFT JOIN`, `having` | `ProductRepositoryImpl#findLowStock`, `StockItemRepositoryImpl#valuationByWarehouse` |
| Arithmetic (`cb.prod`, `cb.sum`), `cb.function("ROUND", …)` | `StockItemRepositoryImpl#valuationByWarehouse`, `ProductRepositoryImpl#adjustPrices` |
| `CriteriaUpdate` (bulk UPDATE) | `ProductRepositoryImpl#adjustPrices` |
| `CriteriaDelete` (bulk DELETE) | `StockMovementRepositoryImpl#purgeOlderThan` |

---

## API reference

Base path: `/api/v1`. The authoritative contract is the RAML in [`src/main/resources/api`](src/main/resources/api/README.md).

| Method | Path | Purpose | Success |
|--------|------|---------|---------|
| GET | `/categories` | list (paged, sortable) | 200 |
| POST | `/categories` | create | 201 + Location + ETag |
| GET / PUT / DELETE | `/categories/{id}` | read (ETag) / replace (If-Match) / delete (409 if it still has products) | 200 / 200 / 204 |
| GET | `/categories/{id}/products` | nested: products of a category (paged) | 200 |
| GET | `/suppliers?active=&name=` | list (paged, sortable) | 200 |
| POST | `/suppliers` | create | 201 |
| GET / PUT / PATCH / DELETE | `/suppliers/{id}` | read / replace / partial update / delete (409 if linked) | 200 / 200 / 200 / 204 |
| GET | `/suppliers/{id}/products` | nested: products of a supplier | 200 |
| GET | `/warehouses?city=` | list (not paged) | 200 |
| POST | `/warehouses` | create | 201 |
| GET / PUT / DELETE | `/warehouses/{id}` | read / replace (409 if capacity < stored units) / delete (409 if it holds stock) | 200 / 200 / 204 |
| GET | `/warehouses/{id}/stock?minQuantity=&belowReorder=` | nested: stock rows | 200 |
| GET | `/products?name=&categoryId=&supplierId=&warehouseId=&status=&minPrice=&maxPrice=&lowStock=` | Criteria API search (paged, sortable) | 200 |
| OPTIONS | `/products` | allowed methods | 204 + Allow |
| POST | `/products` | create | 201 + Location + ETag |
| POST | `/products/bulk` | create up to 1000 (batch insert, all or nothing) | 201 |
| PATCH | `/products/prices` | bulk price change in % (`CriteriaUpdate`) | 200 + count |
| PATCH | `/products/status` | bulk status change (JPQL `@Modifying`) | 200 + count |
| GET | `/products/export?categoryId=&status=&sort=` | CSV download | 200 text/csv |
| POST | `/products/import` | CSV upload (multipart, part `file`) | 201 + count |
| HEAD | `/products/sku/{sku}` | does the SKU exist? | 200 / 404 |
| GET | `/products/by-status/{status};categoryId=;minPrice=;maxPrice=` | search using matrix variables | 200 |
| GET | `/products/{id}` | read with suppliers; `If-None-Match` → 304 | 200 / 304 |
| PUT / PATCH / DELETE | `/products/{id}` | replace / partial update / delete (409 if it has stock history) | 200 / 200 / 204 |
| GET | `/products/{id}/suppliers` | nested: suppliers | 200 |
| PUT / DELETE | `/products/{id}/suppliers/{supplierId}` | link (idempotent) / unlink | 201 or 204 / 204 |
| GET | `/products/{id}/stock` | nested: stock per warehouse | 200 |
| POST | `/inventory/receipts` | goods in (pessimistic lock; capacity check) | 201 + Location of the movement |
| POST | `/inventory/receipts/batch` | several receipts in one transaction | 201 |
| POST | `/inventory/issues` | goods out (409 if insufficient) | 201 |
| POST | `/inventory/transfers` | warehouse → warehouse (deadlock-safe lock order) | 201 |
| GET | `/stock-items?productId=&warehouseId=&minQuantity=&belowReorder=` | stock rows | 200 |
| GET | `/stock-items/{id}` | one stock row (ETag) | 200 |
| PUT | `/stock-items/{id}/quantity` | stock-count adjustment, **If-Match required** (optimistic lock) | 200 / 412 / 428 |
| GET | `/stock-movements?productId=&warehouseId=&type=&from=&to=` | journal (Specifications, paged) | 200 |
| DELETE | `/stock-movements?before=` | bulk purge (`CriteriaDelete`) | 200 + count |
| GET | `/stock-movements/{id}` | one movement | 200 |
| GET | `/reports/stock-valuation` | units and value per warehouse | 200 |
| GET | `/reports/category-summary?minProducts=` | count/avg/min/max per category (`GROUP BY … HAVING`) | 200 |
| GET | `/reports/low-stock` | products below their re-order level | 200 |
| GET | `/reports/out-of-stock` | products with no stock (`NOT EXISTS`) | 200 |
| GET | `/reports/top-products?limit=` | highest stock value (JPQL constructor expression) | 200 |
| GET | `/reports/movement-summary?from=&to=` | movements per type (native SQL) | 200 |

Spring also answers `HEAD` for every `GET` mapping and `OPTIONS` for every path.

---

## curl examples

The examples assume `SERVER_PORT=8090`. In PowerShell, use `curl.exe` and escape the inner quotes, or
use Git Bash.

```bash
B=http://localhost:8090/api/v1

# search: low-stock ACTIVE products of supplier 2, most expensive first, page 0 of 5
curl "$B/products?supplierId=2&status=ACTIVE&lowStock=true&sort=unitPrice,desc&size=5"

# matrix variables
curl "$B/products/by-status/ACTIVE;categoryId=1;minPrice=30"

# create -> 201, Location, ETag "0"
curl -i -H "Content-Type: application/json" -X POST "$B/products" \
     -d '{"sku":"ELE-1099","name":"Webcam","unitPrice":59.90,"reorderLevel":10,"categoryId":1,"supplierIds":[1,2]}'

# conditional GET -> 304
curl -i -H 'If-None-Match: "0"' "$B/products/1"

# partial update guarded by the ETag -> 200 + ETag "1" (or 412 if someone changed it first)
curl -i -H "Content-Type: application/merge-patch+json" -H 'If-Match: "0"' -X PATCH "$B/products/1" -d '{"unitPrice":25.99}'

# HEAD and OPTIONS
curl -I "$B/products/sku/ELE-1001"
curl -i -X OPTIONS "$B/products"

# stock: receive, issue, transfer (each answers 201 with Location: /api/v1/stock-movements/{id})
curl -i -H "Content-Type: application/json" -H "X-Operator: alice" -X POST "$B/inventory/receipts" \
     -d '{"productId":2,"warehouseId":1,"quantity":40,"reference":"PO-2026-0042"}'
curl -i -H "Content-Type: application/json" -X POST "$B/inventory/issues"    -d '{"productId":2,"warehouseId":1,"quantity":5}'
curl -i -H "Content-Type: application/json" -X POST "$B/inventory/transfers" -d '{"productId":1,"fromWarehouseId":1,"toWarehouseId":3,"quantity":20}'

# stock count with optimistic locking: read the ETag, then send it back
curl -i "$B/stock-items/1"                                     # ETag: "0"
curl -i -H "Content-Type: application/json" -H 'If-Match: "0"' -X PUT "$B/stock-items/1/quantity" -d '{"quantity":95,"reason":"Annual count"}'

# bulk operations
curl -H "Content-Type: application/json" -X PATCH "$B/products/prices" -d '{"categoryId":2,"percentage":10}'
curl -H "Content-Type: application/json" -X PATCH "$B/products/status" -d '{"productIds":[5,6],"status":"DISCONTINUED"}'
curl -X DELETE "$B/stock-movements?before=2025-01-01T00:00:00Z"

# CSV export and import
curl -OJ "$B/products/export?categoryId=2"
curl -F "file=@src/main/resources/api/examples/products-import.csv;type=text/csv" "$B/products/import"

# journal and reports
curl "$B/stock-movements?productId=2&type=IN&from=2026-01-01T00:00:00Z&sort=occurredAt,desc"
curl "$B/reports/stock-valuation"
curl "$B/reports/category-summary?minProducts=3"
curl "$B/reports/low-stock"
curl "$B/reports/top-products?limit=3"
```

---

## Error responses

Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem detail
(`Content-Type: application/problem+json`). Clients never see stack traces, SQL or class names.

```json
{
  "type": "urn:problem-type:insufficient-stock",
  "title": "Insufficient stock",
  "status": 409,
  "detail": "Only 65 unit(s) available, 1000 requested",
  "instance": "/api/v1/inventory/issues",
  "timestamp": "2026-12-09T18:40:37.480Z",
  "correlationId": "0bf56f8c-b43b-425c-b9fd-8223d77f0767"
}
```

| Status | `type` (after `urn:problem-type:`) | When |
|--------|------|------|
| 400 | `validation-error` (with `errors[]`), `invalid-request`, `invalid-sort` | invalid body or parameter, unknown sort property, bad CSV |
| 404 | `not-found` | unknown id in the URL |
| 409 | `conflict`, `insufficient-stock`, `concurrent-modification`, `lock-timeout`, `data-integrity` | duplicates, still in use, not enough stock or capacity, concurrent update |
| 412 | `precondition-failed` | `If-Match` does not match the current ETag |
| 422 | `invalid-reference` | the body references an id that does not exist |
| 428 | `precondition-required` | stock adjustment without `If-Match` |
| 500 | `internal-error` | anything unexpected (the details go to the server log with the correlation id) |

---

## Database operations in detail

* **CRUD**: every resource. Reads run in `@Transactional(readOnly = true)` and writes in `@Transactional`.
  `saveAndFlush` makes sure the response already carries the incremented `@Version`.
* **Batch insert**: entities use `SEQUENCE` ids with `allocationSize = 50` and
  `hibernate.jdbc.batch_size: 50`, so `saveAll` (`/products/bulk`) sends the INSERTs in JDBC batches.
  The CSV import uses `EntityManager.persist`, with `flush()` + `clear()` every 50 rows to keep memory flat.
* **Bulk update**: `CriteriaUpdate` (`PATCH /products/prices`) and a JPQL `@Modifying` query
  (`PATCH /products/status`). Bulk statements bypass the persistence context, so they bump `version` and set
  the audit columns themselves. They also clear the persistence context afterwards.
* **Bulk delete**: `CriteriaDelete` (`DELETE /stock-movements?before=`).
* **Pessimistic locking**: receipts, issues and transfers read the stock row with `SELECT … FOR UPDATE`
  (`@Lock(PESSIMISTIC_WRITE)`, with a 3 s lock timeout). Receipts and transfers also lock the target
  warehouse row, so the capacity check cannot race. Transfers always lock rows in ascending
  warehouse-id order to prevent deadlocks. `InventoryApiIT#concurrentIssuesNeverOversell` shows the effect:
  12 threads try to take 5 units each from 40, exactly 8 succeed, and stock ends at 0.
* **Optimistic locking**: every entity has `@Version`, which the API exposes as the `ETag`. Clients send it
  back in `If-Match` and get 412 when it is stale. Stock-count adjustments *require* it (428 without it), and
  `saveAndFlush` turns a race between the check and the UPDATE into 409.
* **Schema**: Flyway. `db/migration/{vendor}` holds the DDL (H2 and PostgreSQL) and `db/migration/common`
  holds the seed data. `spring.jpa.hibernate.ddl-auto=validate` checks that the entity mapping matches the
  schema. See [`db/migration/README.md`](src/main/resources/db/migration/README.md).

---

## RAML specification

The API contract lives in [`src/main/resources/api`](src/main/resources/api/README.md):

```
api/
├── inventory-api.raml     root: title, baseUri, types, traits, resourceTypes and all 36 resources / 53 methods
├── types/                 37 RAML 1.0 DataType fragments (one per type), each with an example
├── traits/                pageable, sortable, conditionalUpdate, optimisticLock, operatorTracked,
│                          correlated, validated, referencing, conflicting
├── resourceTypes/         collection, item, readOnlyItem, report
├── examples/              JSON / CSV examples used by the types and responses
└── docs/conventions.md    paging, sorting, ETag, error conventions
```

Validate it with the open-source RAML 1.0 reference parser, `raml-1-parser` (Apache-2.0). This needs
Node.js:

```bash
cd tools/raml
npm install
npm run validate
```

Expected output: the list of resources and `53 methods, 37 types, 0 error(s), 0 warning(s)`.
The parser also checks every example against its type. Details are in the
[RAML README](src/main/resources/api/README.md).

The running application serves the same files at `http://localhost:8080/api-spec/inventory-api.raml`.

---

## Running against PostgreSQL

The `postgres` profile uses its own schema (`inventory`), so it does not clash with other applications in
the same database. The password is read **only** from the `DB_PASSWORD` environment variable.

```powershell
$env:DB_PASSWORD = '<password of testuser>'   # never commit it
$env:SERVER_PORT = 8090
mvn spring-boot:run "-Dspring-boot.run.profiles=postgres"
```

Optional overrides: `DB_URL` (default `jdbc:postgresql://localhost:5432/testdb?currentSchema=inventory`) and
`DB_USERNAME` (default `testuser`). Flyway creates the schema and seeds it on the first start.

Tested with PostgreSQL 18.6. Flyway 11 (managed by Spring Boot 3.5) logs a warning that PostgreSQL 18 is
newer than the versions it was tested with. The migrations still run without problems.

---

## Tests and coverage

```bash
mvn verify
```

| Test | Kind | What it covers |
|------|------|----------------|
| `util/*Test` | plain JUnit 5, `@ParameterizedTest` | ETag parsing, CSV escaping and parsing, log sanitising |
| `service/InventoryServiceTest`, `service/ProductServiceTest` | Mockito (`@Mock`, `@InjectMocks`, `ArgumentCaptor`) | stock rules, locking flow, adjustments, CSV import validation, bulk rules |
| `controller/ProductControllerTest`, `controller/InventoryControllersTest` | `@WebMvcTest` + `@MockitoBean` + `MockMvc` | URL mapping, parameter/matrix/header binding, status codes, Location/ETag, ProblemDetail, multipart |
| `repository/ProductRepositoryTest`, `repository/StockRepositoryTest` | `@DataJpaTest` (H2 + Flyway seed) | every Criteria API query, `CriteriaUpdate`/`CriteriaDelete`, JPQL, native SQL, Specifications, batching, optimistic locking |
| `integration/InventoryApiIT` | `@SpringBootTest` + `MockMvc` (run by **Failsafe**) | full flows over real SQL and transactions, plus a concurrency test of the pessimistic lock |
| `integration/RestAssuredApiIT` | `@SpringBootTest(RANDOM_PORT)` + RestAssured (run by **Failsafe**) | actual HTTP requests, JSON responses, headers, and problem responses |
| `integration/InventoryCucumberIT` | Cucumber + Spring + RestAssured (run by **Failsafe**) | feature-driven API acceptance scenario against the embedded server |

JaCoCo merges the unit and integration coverage into `target/site/jacoco/index.html`, and `mvn verify`
fails below 80 % line coverage.

The JaCoCo HTML and XML reports are written to `target/site/jacoco/` by `mvn verify`; the build enforces
the configured 80 % minimum line coverage across unit and integration tests.

### JMeter API performance report

Install Apache JMeter 5.6 or newer and start the API (default `http://localhost:8080`). Run the included
plan on Windows:

```powershell
.\tools\jmeter\run-performance-test.ps1 -HostName localhost -Port 8080 -Threads 20 -RampUpSeconds 15 -Loops 50
```

Or run it directly with JMeter:

```bash
jmeter -n -t src/test/jmeter/inventory-api-load-test.jmx \
  -Jhost=localhost -Jport=8080 -Jthreads=20 -JrampUp=15 -Jloops=50 \
  -l target/jmeter/results.jtl -e -o target/jmeter/report
```

Each PowerShell run writes timestamped `target/jmeter/results-*.jtl` and `target/jmeter/report-*/index.html`
outputs. The report includes throughput, response-time percentiles, and error rates. Use a test/staging
instance, and tune thread/loop counts to the capacity of that environment.

---

## Build, plugins and security scans

| Plugin | Purpose |
|--------|---------|
| `spring-boot-maven-plugin` | executable jar, `spring-boot:run`, `build-info` (shown by `/actuator/info`) |
| `maven-compiler-plugin` | `--release 17`, `-parameters` |
| `maven-surefire-plugin` | unit and slice tests (`*Test`) |
| `maven-failsafe-plugin` | integration tests (`*IT`) |
| `jacoco-maven-plugin` 0.8.16 | coverage of both runs, merged; 80 % line-coverage gate |
| `license-maven-plugin` 2.4.0 | third-party license report (`target/generated-sources/license/THIRD-PARTY.txt`) |

The pom also contains the standard Maven metadata (`<licenses>`, `<developers>`, `<scm>`, `<url>`). It
overrides the patch versions of Tomcat, Jackson, the PostgreSQL driver and Log4j API for known CVEs. Every
dependency is open source (see `THIRD-PARTY-NOTICES.txt`). To refresh that file:

```bash
mvn license:add-third-party -Dlicense.outputDirectory=. -Dlicense.thirdPartyFilename=THIRD-PARTY-NOTICES.txt
```

The optional `security` profile:

```bash
mvn -Psecurity verify                     # SpotBugs + FindSecBugs (target/spotbugsXml.xml, spotbugs.html)
mvn -Psecurity dependency-check:check     # OWASP Dependency-Check (downloads the NVD feed; slow the first time)
mvn -Psecurity sonar:sonar                # needs SonarQube on localhost:9000 and SONAR_TOKEN
```

Security-relevant choices: no stack traces or SQL in responses, an allow-list for sort properties, escaped
`LIKE` wildcards, the `X-Correlation-Id` header must match a safe pattern, client values are sanitised before
logging (CWE-117), CSV export guards against formula injection (CWE-1236), uploads are limited to 1 MB,
page size is capped at 100, and the H2 console is disabled. The `X-Operator` header is informational only.
The API has **no authentication**, because it is a local POC. Add Spring Security before exposing it.

---

## Suggested learning path

1. `entity/*`: the relationships, `AuditableEntity` and the sequences in `V1__create_schema.sql`.
2. `CategoryController` → `CategoryService` → `CategoryRepository`: the simplest full CRUD slice.
3. `ProductRepositoryImpl`: read it top to bottom alongside `ProductRepositoryTest`. Every Criteria API
   concept appears there.
4. `InventoryService`: transactions and both locking styles. Then run
   `InventoryApiIT#concurrentIssuesNeverOversell`.
5. `GlobalExceptionHandler` and `ETags`: HTTP semantics (status codes, ETag/If-Match, ProblemDetail).
6. `src/main/resources/api/inventory-api.raml`: compare the contract with the controllers, then validate it.

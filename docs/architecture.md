# Architecture

## Purpose and scope

This project is a learning-focused inventory management REST API. It demonstrates a layered Spring Boot
application, relational persistence, validation, transactional stock operations, and a RAML API contract.
It is not a complete production deployment blueprint: authentication and authorization are not implemented.

## System context

```text
 REST clients
     |
     | HTTP: JSON, CSV, multipart
     v
 Spring Boot application ------------------ RAML contract
     |                                        /api-spec/inventory-api.raml
     |
     | Spring Data JPA / Hibernate
     v
 H2 (default) or PostgreSQL (postgres profile)
```

The versioned API is rooted at `/api/v1`. The RAML source under
[`src/main/resources/api`](../src/main/resources/api/README.md) is the API contract and is also served by the
running application.

## Application structure

```text
HTTP request
    |
    v
Servlet filters
    |-- CorrelationIdFilter: X-Correlation-Id and logging MDC
    `-- SecurityHeadersFilter: defensive response headers
    |
    v
Controllers (controller/)
    |-- HTTP mapping, request binding, validation, response headers/status
    |-- DTOs (dto/, dto/report/)
    `-- GlobalExceptionHandler: RFC 9457 ProblemDetail responses
    |
    v
Services (service/)
    |-- business rules and transaction boundaries
    |-- InventoryMapper: entity-to-response mapping
    `-- ETags: optimistic concurrency preconditions
    |
    v
Repositories (repository/)
    |-- Spring Data repositories and derived queries
    |-- JPQL/native queries and Specifications
    `-- custom Criteria API implementations
    |
    v
JPA entities (entity/) -> H2 or PostgreSQL
```

### Layer responsibilities

| Layer | Responsibility |
|---|---|
| `controller` | Exposes REST endpoints, binds path/query/header/body input, delegates to services, and sets HTTP responses. |
| `dto` | Defines request/response shapes and Bean Validation constraints; report DTOs are in `dto/report`. |
| `service` | Applies catalog and inventory rules and owns read-only/write transaction boundaries. |
| `repository` | Loads and persists entities using Spring Data, JPQL, native SQL, Specifications, and JPA Criteria API. |
| `entity` | Represents categories, suppliers, products, warehouses, stock rows, and movement history. |
| `mapper` | Converts entities into API response DTOs without exposing persistence entities over HTTP. |
| `exception` | Maps validation, missing-resource, conflict, and concurrency failures into API problem responses. |
| `config` and `util` | Configure auditing and web behavior; provide correlation, response headers, ETags, CSV handling, and log sanitizing. |

## Data model

```text
Category 1 ---- * Product * ---- * Supplier
                         |
                         1
                         |
                         *
                     StockItem
                         *
                         |
                         1
                    Warehouse

Product 1 ---- * StockMovement * ---- 0..1 source Warehouse
                                  `--- 0..1 target Warehouse
```

Each `StockItem` represents one product in one warehouse; the product/warehouse pair is unique. Its quantity
cannot be negative. A `StockMovement` records a receipt, issue, transfer, or adjustment. `AuditableEntity`
provides a version and audit timestamps/user fields to the entities.

Flyway owns the schema. Vendor-specific DDL lives in
[`src/main/resources/db/migration`](../src/main/resources/db/migration/README.md), while portable seed data
is shared. Hibernate validates the schema at startup rather than generating it.

## Request and error flow

1. Filters assign or propagate `X-Correlation-Id` and add defensive HTTP response headers.
2. A controller binds input into DTOs and triggers Bean Validation.
3. The service applies business rules inside a transaction and calls repositories.
4. The service maps results to response DTOs; the controller sets status, `Location`, and conditional headers as needed.
5. `GlobalExceptionHandler` returns RFC 9457 `application/problem+json` bodies. Unexpected details are logged
   server-side and are not returned to clients.

The API uses HTTP ETags backed by JPA `@Version` for conditional updates. Stock count adjustments require
`If-Match`; stale versions fail rather than silently overwriting a concurrent change.

## Transactions and concurrency

- Service reads are read-only by default; writes use transactional methods.
- Receipts, issues, and transfers lock stock rows pessimistically while applying quantity changes. Receipt and
  transfer capacity checks also lock the affected warehouse.
- Transfers acquire stock locks in ascending warehouse-id order to reduce deadlock risk.
- Stock count adjustments use optimistic locking and require the current stock-item ETag.
- Batch product creation and batch receipts execute within a transaction; a failed batch is not partially applied.

## Runtime configuration

| Setting | Default / behavior |
|---|---|
| Java | 17 or newer |
| Database | In-memory H2; PostgreSQL is selected with the `postgres` Spring profile. |
| HTTP port | `SERVER_PORT`, default `8080`. |
| Database password | `DB_PASSWORD`; credentials are not stored in the application configuration. |
| PostgreSQL URL/user | `DB_URL` and `DB_USERNAME` can override the profile defaults. |
| Schema | Flyway migrations; Hibernate uses `ddl-auto: validate`. |

The default configuration is intended for local development and tests. The PostgreSQL profile is documented in
the [main README](../README.md#running-against-postgresql).

## Security and operational boundaries

The API has no login, authentication, or authorization. `X-Operator` is optional, client-supplied movement
metadata; it is not proof of identity. The security-header filter adds `X-Content-Type-Options`,
`X-Frame-Options`, `Referrer-Policy`, and `Cross-Origin-Resource-Policy`, and applies a restrictive CSP to
`/api/**`. These headers do not replace authentication or network controls. Do not expose this demo to
untrusted networks without adding the required access controls.

Correlation IDs allow a client-reported problem response to be matched with server logs. Actuator exposes
health and build information only.

## Verification

`mvn verify` runs JUnit unit/slice tests and Failsafe integration tests, merges their JaCoCo data, writes HTML
and XML coverage reports under `target/site/jacoco/`, and enforces the configured minimum line coverage.
RestAssured and Cucumber tests exercise the API over an embedded HTTP server. The JMeter plan and report
runner are documented in the [README](../README.md#jmeter-api-performance-report).

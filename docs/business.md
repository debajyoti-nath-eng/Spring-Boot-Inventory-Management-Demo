# Business Overview

## Purpose and boundaries

The application models a small inventory operation: maintain a product catalog and its reference data, track
quantities at warehouses, record every stock change, and provide operational reports.

The project does not implement user accounts, authentication, authorization, purchase orders, sales orders,
invoicing, or supplier ordering. The personas below describe typical users of an inventory system; they are
not application roles, because access control is not implemented.

## Business concepts

| Concept | Meaning |
|---|---|
| Category | Groups products. A category name is unique regardless of letter case and cannot be deleted while products use it. |
| Product | Catalog item identified by a unique SKU, with a name, unit price, reorder level, status, category, and optional suppliers. |
| Supplier | Reference record associated with products. Supplier codes are unique; a supplier cannot be deleted while products remain linked. |
| Warehouse | A storage location with a unique code, city, active flag, and maximum unit capacity. It cannot be deleted while stock records exist. |
| Stock item | The current quantity of one product at one warehouse. There is at most one row per product/warehouse pair, and quantity cannot be negative. |
| Stock movement | Journal entry describing a quantity change, including movement type, product, affected warehouse(s), quantity, time, and optional reference/note/operator metadata. |

Products and suppliers have a many-to-many relationship. Stock is held per product and warehouse, while the
movement journal explains how stock changed over time.

## Typical workflows

### 1. Maintain catalog and reference data

Create categories, suppliers, and warehouses before creating products that refer to them. Create a product
with its category and optional supplier links, then use product search to browse or filter the catalog.
Products can be fully replaced or partially updated; supplier links can be added or removed separately.

Products with stock history cannot be deleted. Set their status to `DISCONTINUED` instead so the historical
movement records continue to refer to the product. Discontinued products cannot receive new stock; existing
stock can still be issued or transferred.

### 2. Receive goods

Submit a receipt with a product, destination warehouse, and positive quantity. The product and warehouse
must exist; both must be active for a receipt. The receipt is rejected if the warehouse would exceed its
capacity. A successful receipt increases the stock row (creating it if necessary) and creates an `IN`
movement record. A batch receipt is processed as one transaction.

An optional external reference, note, and `X-Operator` value can be stored with the movement. `X-Operator`
is informational client input, not an authenticated user identity.

### 3. Issue goods

Submit an issue with the product, warehouse, and positive quantity. The warehouse must be active and enough
stock must be available. The operation decreases stock and records an `OUT` movement. If no stock row exists
or the requested quantity exceeds the available quantity, the operation fails without allowing a negative
balance.

### 4. Transfer goods between warehouses

Submit a product, source warehouse, destination warehouse, and positive quantity. The two warehouses must
differ and be active; the source must have enough units and the destination must have capacity. The transfer
updates both stock rows and writes one `TRANSFER` movement with source and destination information in a
single transaction.

### 5. Perform a stock count

Read the stock item and its ETag, then submit the counted quantity with that ETag in `If-Match`. The API
sets the current quantity and records an `ADJUSTMENT` movement representing the signed difference. A
missing precondition returns HTTP 428; a stale ETag returns HTTP 412 (or a concurrent-write conflict).

### 6. Monitor stock and review activity

Users can search products and stock rows, filter the movement journal, and retrieve reports for warehouse
valuation, category summaries, low-stock and out-of-stock products, top products by stock value, and movement
totals over a time range. Product data can also be exported as CSV or imported from a CSV file. Bulk product
creation and CSV import accept up to 1,000 rows per request.

The movement API does not edit individual journal entries. It does support bulk purging entries older than
a supplied cutoff; operators should account for that capability when setting retention procedures.

## Core business rules

| Rule | Result when violated |
|---|---|
| Product SKU, supplier code, warehouse code, and category name must be unique (category comparison is case-insensitive). | Conflict response; duplicates are not accepted. |
| Product, warehouse, category, and supplier references must point to existing records. | Invalid-reference or not-found problem response. |
| A receipt requires an active product and active warehouse and must fit the warehouse's total unit capacity. | Conflict response; stock and journal remain unchanged. |
| An issue or transfer cannot remove more units than are available. | Conflict response; no negative stock is committed. |
| A transfer must use different source and target warehouses. | Validation error. |
| A stock count must include the current ETag. | HTTP 428 when missing, HTTP 412 when stale. |
| A warehouse's capacity cannot be reduced below its current stored units. | Conflict response. |
| A category with products, supplier linked to products, or warehouse with stock rows cannot be deleted. | Conflict response; first remove links or associated data as appropriate. |
| A product with movement history cannot be deleted. | Conflict response; discontinue it instead. |
| One receipt or issue quantity must be positive and no greater than 1,000,000. | Validation error. |

Most business and validation failures use RFC 9457 problem details (`application/problem+json`). See the
[API error reference](../README.md#error-responses) for the status/type mapping.

## API entry points

All operations use the `/api/v1` base path. The most common workflows are:

| Workflow | API |
|---|---|
| Browse catalog | `GET /products` |
| Create product | `POST /products` |
| Add stock | `POST /inventory/receipts` |
| Remove stock | `POST /inventory/issues` |
| Move stock | `POST /inventory/transfers` |
| Reconcile stock | `PUT /stock-items/{id}/quantity` with `If-Match` |
| Review movement history | `GET /stock-movements` |
| Review current inventory value | `GET /reports/stock-valuation` |
| Review replenishment candidates | `GET /reports/low-stock` and `GET /reports/out-of-stock` |
| Exchange catalog data | `GET /products/export` and `POST /products/import` |

For the complete endpoint contract and payload examples, see the [API reference](../README.md#api-reference)
and [RAML documentation](../src/main/resources/api/README.md).

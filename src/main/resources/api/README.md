# RAML 1.0 API specification

This folder holds the **contract** of the Inventory Management REST API, written in
[RAML 1.0](https://github.com/raml-org/raml-spec/blob/master/versions/raml-10/raml-10.md) (RESTful API
Modeling Language), a YAML-based, vendor-neutral standard for describing REST APIs. The controllers in
`com.example.inventory.controller` implement exactly what this specification describes.

The running application serves this folder at `/api-spec/`, for example
`http://localhost:8080/api-spec/inventory-api.raml`.

## Files

| Path | RAML construct | Purpose |
|------|----------------|---------|
| `inventory-api.raml` | root document (`#%RAML 1.0`) | `title`, `version`, `baseUri`, `mediaType`, the `types` / `traits` / `resourceTypes` declarations, and all resources and methods |
| `types/*.raml` | `#%RAML 1.0 DataType` fragments | one data type per file: entities (`Product` …), requests (`ProductRequest` …), pages (`ProductPage` …), reports and `ProblemDetail`. Most carry an `example` |
| `traits/*.raml` | `#%RAML 1.0 Trait` fragments | reusable method traits, applied with `is: [...]` |
| `resourceTypes/*.raml` | `#%RAML 1.0 ResourceType` fragments | reusable resource templates, applied with `type: {...}` |
| `examples/*` | plain JSON / CSV | examples referenced with `!include` from types and responses |
| `docs/conventions.md` | `documentation` | human-readable conventions (paging, ETags, errors) |

### Traits

| Trait | Adds |
|-------|------|
| `pageable` | `page` and `size` query parameters (Spring Data `Pageable`) |
| `sortable` | repeatable `sort=property,asc\|desc`. Parameters: `<<sortableFields>>`, `<<defaultSort>>` |
| `conditionalUpdate` | optional `If-Match` header + `412` response |
| `optimisticLock` | **required** `If-Match` + `409`, `412`, `428` responses |
| `operatorTracked` | optional `X-Operator` header |
| `correlated` | optional `X-Correlation-Id` header |
| `validated` | `400` ProblemDetail response with `errors[]` |
| `referencing` | `422` response for references to unknown ids |
| `conflicting` | `409` response. Parameter: `<<reason>>` |

### Resource types

| Resource type | Methods | Parameters |
|---------------|---------|------------|
| `collection` | `get?`, `post?` (201 + Location + ETag) | `listType`, `itemType`, `requestType` |
| `item` | `get?` (ETag), `put?`, `delete?` | `itemType`, `requestType` |
| `readOnlyItem` | `get` | `itemType` |
| `report` | `get` returning `<<rowType>>[]` | `rowType`, `summary` |

A `?` after a method name makes it optional: the method is only added to resources that declare it
themselves. Values such as `<<resourcePathName>>` are filled in by the RAML processor.

### What RAML cannot express

* **Matrix variables** (`/products/by-status/ACTIVE;categoryId=1`). RAML has no matrix parameters, so
  the whole path segment is declared as a URI parameter with a `pattern`.
* **`ETag` values tied to `@Version`.** The spec declares the header. The descriptions explain how it is used.

## Validating

Use the open-source RAML 1.0 reference parser
[`raml-1-parser`](https://github.com/raml-org/raml-js-parser-2) (Apache-2.0). The validator script and its
`package.json` are in [`tools/raml`](../../../../tools/raml). Node.js 18+ is required:

```bash
cd tools/raml
npm install          # installs raml-1-parser into tools/raml/node_modules (git-ignored)
npm run validate     # = node validate-raml.js
```

The script loads `inventory-api.raml` with every `!include`, applies traits and resource types,
type-checks every declaration, **validates every example against its type**, prints the expanded list of
resources and methods, and exits with code 1 if there are errors. Expected result:

```
53 methods, 37 types, 0 error(s), 0 warning(s)
```

Other free tools that read RAML 1.0:

* **raml2html** (`npm i -g raml2html`, MIT): generates HTML documentation:
  `raml2html src/main/resources/api/inventory-api.raml > target/api.html`
* **AMF / webapi-parser** (Apache-2.0): the newer MuleSoft parser. It also converts RAML to OpenAPI.
* **API Designer / API Console** (open source): an editor and an interactive console.

## Keeping it in sync

When you change a controller or DTO, update the matching resource or type here, then run the validator.
The integration test `InventoryApiIT#reports` checks that the application serves the root file.

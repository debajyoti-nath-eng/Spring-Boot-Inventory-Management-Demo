## Conventions

* **Base path**: every endpoint lives under `/api/v1`.
* **JSON**: request and response bodies are `application/json`; properties that are `null` are omitted.
* **Paging**: paged collections accept `page` (zero-based) and `size` (1-100, default 20) and return
  `{ content, page, size, totalElements, totalPages, first, last }`.
* **Sorting**: `sort=property,asc|desc`, repeatable. Unknown properties are rejected with 400.
* **Create**: `POST` answers `201 Created` with a `Location` header pointing at the new resource.
* **Concurrency**: single-resource responses carry `ETag: "<version>"`. Send it back as `If-Match` on
  `PUT`, `PATCH` and `DELETE`; a stale value gives `412 Precondition Failed`. Stock-count adjustments
  *require* `If-Match` (`428 Precondition Required` without it).
* **Conditional GET**: `If-None-Match` with the current ETag on `GET /products/{id}` gives `304 Not Modified`.
* **Errors**: RFC 9457 problem details (`application/problem+json`) with `type`, `title`, `status`,
  `detail`, `timestamp`, `correlationId` and, for validation errors, `errors[]`.
* **Correlation**: send `X-Correlation-Id` (letters, digits, dashes, at most 64) to trace a request; the
  service echoes it (or a generated UUID) in the response header of the same name.

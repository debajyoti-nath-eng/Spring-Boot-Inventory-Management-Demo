# Flyway migrations

Flyway runs these scripts once, in version order, and records each in the `flyway_schema_history` table.
`application.yml` sets

```yaml
spring.flyway.locations: classpath:db/migration/{vendor},classpath:db/migration/common
```

Spring Boot replaces `{vendor}` with the database in use (`h2` or `postgresql`). Each database therefore
gets its own DDL, while the seed data is shared.

| File | Contents |
|------|----------|
| `h2/V1__create_schema.sql` | sequences, tables, constraints and indexes for H2 |
| `postgresql/V1__create_schema.sql` | the same for PostgreSQL (the syntax happens to be identical here) |
| `common/V2__seed_data.sql` | portable seed data: 3 categories, 3 suppliers, 3 warehouses, 8 products, supplier links, 9 stock rows, 9 opening movements |

Notes:

* **Sequences, not identity columns.** Hibernate can batch INSERTs only when it knows the id before the
  INSERT. `INCREMENT BY 50` must equal the entity's `allocationSize = 50`. Hibernate's "pooled" optimizer
  treats each sequence value as the top of a block of 50, so `START WITH 1050` makes the first generated id
  1001, well clear of the hand-picked seed ids (below 1000).
* **Constraints protect the data even if the code has a bug:** unique SKU and codes, a unique
  (product, warehouse) stock row, `CHECK (quantity >= 0)`, `CHECK (unit_price >= 0)`, and foreign keys.
* **Never edit a migration that has already run.** Flyway stores a checksum and refuses to start if it
  changes. Add `V3__...sql` instead.
* `spring.jpa.hibernate.ddl-auto=validate`: Hibernate never changes the schema. It only checks that the
  entities match it, so a forgotten column fails at start-up and not at run time.

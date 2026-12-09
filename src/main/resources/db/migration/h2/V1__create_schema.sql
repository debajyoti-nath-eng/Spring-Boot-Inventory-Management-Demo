-- H2 schema (PostgreSQL-compatible syntax). Flyway runs this once and records it in flyway_schema_history.
--
-- Ids come from SEQUENCES (not IDENTITY columns) so Hibernate can batch INSERTs: with a sequence Hibernate
-- knows the id before the INSERT and can send 50 INSERTs in one JDBC batch. INCREMENT BY 50 must equal the
-- entity's allocationSize. Hibernate's "pooled" optimizer treats each value as the top of a block of 50, so
-- START WITH 1050 makes the first generated id 1001, well clear of the hand-picked seed ids (< 1000).

CREATE SEQUENCE category_seq       START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE supplier_seq       START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE warehouse_seq      START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE product_seq        START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE stock_item_seq     START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE stock_movement_seq START WITH 1050 INCREMENT BY 50;

CREATE TABLE category (
    id                 BIGINT        PRIMARY KEY,
    name               VARCHAR(100)  NOT NULL,
    description        VARCHAR(500),
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT uk_category_name UNIQUE (name)
);

CREATE TABLE supplier (
    id                 BIGINT        PRIMARY KEY,
    code               VARCHAR(20)   NOT NULL,
    name               VARCHAR(150)  NOT NULL,
    email              VARCHAR(150),
    phone              VARCHAR(30),
    active             BOOLEAN       NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT uk_supplier_code UNIQUE (code)
);

CREATE TABLE warehouse (
    id                 BIGINT        PRIMARY KEY,
    code               VARCHAR(20)   NOT NULL,
    name               VARCHAR(150)  NOT NULL,
    city               VARCHAR(100)  NOT NULL,
    capacity           INTEGER       NOT NULL,
    active             BOOLEAN       NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT uk_warehouse_code UNIQUE (code),
    CONSTRAINT ck_warehouse_capacity CHECK (capacity > 0)
);

CREATE TABLE product (
    id                 BIGINT        PRIMARY KEY,
    sku                VARCHAR(20)   NOT NULL,
    name               VARCHAR(150)  NOT NULL,
    description        VARCHAR(1000),
    unit_price         NUMERIC(12,2) NOT NULL,
    reorder_level      INTEGER       NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    category_id        BIGINT        NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT uk_product_sku UNIQUE (sku),
    CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES category (id),
    CONSTRAINT ck_product_price CHECK (unit_price >= 0),
    CONSTRAINT ck_product_reorder CHECK (reorder_level >= 0)
);
CREATE INDEX ix_product_category ON product (category_id);
CREATE INDEX ix_product_status ON product (status);

-- Join table of the Product <-> Supplier @ManyToMany relationship.
CREATE TABLE product_supplier (
    product_id         BIGINT NOT NULL,
    supplier_id        BIGINT NOT NULL,
    CONSTRAINT pk_product_supplier PRIMARY KEY (product_id, supplier_id),
    CONSTRAINT fk_ps_product  FOREIGN KEY (product_id)  REFERENCES product (id),
    CONSTRAINT fk_ps_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (id)
);
CREATE INDEX ix_ps_supplier ON product_supplier (supplier_id);

-- Quantity on hand of one product in one warehouse.
CREATE TABLE stock_item (
    id                 BIGINT        PRIMARY KEY,
    product_id         BIGINT        NOT NULL,
    warehouse_id       BIGINT        NOT NULL,
    quantity           INTEGER       NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT uk_stock_product_warehouse UNIQUE (product_id, warehouse_id),
    CONSTRAINT fk_stock_product   FOREIGN KEY (product_id)   REFERENCES product (id),
    CONSTRAINT fk_stock_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouse (id),
    CONSTRAINT ck_stock_quantity CHECK (quantity >= 0)
);
CREATE INDEX ix_stock_warehouse ON stock_item (warehouse_id);

-- Immutable journal of every stock change (IN / OUT / TRANSFER / ADJUSTMENT).
CREATE TABLE stock_movement (
    id                 BIGINT        PRIMARY KEY,
    product_id         BIGINT        NOT NULL,
    from_warehouse_id  BIGINT,
    to_warehouse_id    BIGINT,
    movement_type      VARCHAR(20)   NOT NULL,
    quantity           INTEGER       NOT NULL,
    reference          VARCHAR(100),
    note               VARCHAR(500),
    performed_by       VARCHAR(100),
    occurred_at        TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(100),
    last_modified_by   VARCHAR(100),
    CONSTRAINT fk_move_product FOREIGN KEY (product_id)        REFERENCES product (id),
    CONSTRAINT fk_move_from    FOREIGN KEY (from_warehouse_id) REFERENCES warehouse (id),
    CONSTRAINT fk_move_to      FOREIGN KEY (to_warehouse_id)   REFERENCES warehouse (id)
);
CREATE INDEX ix_move_product ON stock_movement (product_id);
CREATE INDEX ix_move_occurred ON stock_movement (occurred_at);

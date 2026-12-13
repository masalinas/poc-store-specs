CREATE TABLE stock_lines (
    stock_id        BIGSERIAL PRIMARY KEY,
    product_id      BIGINT         NOT NULL,
    quantity        NUMERIC(18, 4) NOT NULL CHECK (quantity > 0),
    lot             VARCHAR(50)    NULL,
    expiration_date DATE           NULL,
    CONSTRAINT uq_stock_lines_tuple UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)
);

CREATE INDEX idx_stock_lines_product_id ON stock_lines (product_id);

CREATE TABLE stock_operations (
    operation_id    UUID           PRIMARY KEY,
    operation_type  VARCHAR(10)    NOT NULL CHECK (operation_type IN ('ADD', 'REMOVE')),
    status          VARCHAR(16)    NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    product_id      BIGINT         NOT NULL,
    quantity        NUMERIC(18, 4) NOT NULL CHECK (quantity > 0),
    lot             VARCHAR(50)    NULL,
    expiration_date DATE           NULL,
    stock_id        BIGINT         NULL,
    error_code      VARCHAR(32)    NULL,
    error_detail    VARCHAR(500)   NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL
);

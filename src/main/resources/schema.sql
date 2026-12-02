CREATE TABLE IF NOT EXISTS customers (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    email       VARCHAR(160),
    segment     VARCHAR(30)  NOT NULL,
    city        VARCHAR(80)  NOT NULL,
    region      VARCHAR(40)  NOT NULL,
    created_at  DATE         NOT NULL
);

CREATE TABLE IF NOT EXISTS products (
    id          SERIAL PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    category    VARCHAR(60)  NOT NULL,
    unit_price  NUMERIC(10, 2) NOT NULL
);

-- One row per order line. An order (order_ref) can have several lines.
CREATE TABLE IF NOT EXISTS sales (
    id          BIGSERIAL PRIMARY KEY,
    order_ref   VARCHAR(20)  NOT NULL,
    order_date  DATE         NOT NULL,
    customer_id INT          NOT NULL REFERENCES customers (id),
    product_id  INT          NOT NULL REFERENCES products (id),
    quantity    INT          NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(10, 2) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sales_order_date ON sales (order_date);
CREATE INDEX IF NOT EXISTS idx_sales_customer   ON sales (customer_id);
CREATE INDEX IF NOT EXISTS idx_sales_product    ON sales (product_id);
CREATE INDEX IF NOT EXISTS idx_sales_order_ref  ON sales (order_ref);

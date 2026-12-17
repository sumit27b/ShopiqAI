-- Catalogue tables. pgvector tables for RAG chunks are created by Spring AI (vector_store),
-- kept separate from these relational tables.

CREATE TABLE products (
    id                BIGSERIAL PRIMARY KEY,
    brand             VARCHAR(120) NOT NULL,
    model             VARCHAR(120) NOT NULL,
    display_name      VARCHAR(255) NOT NULL,
    brand_key         VARCHAR(120) NOT NULL,
    model_key         VARCHAR(120) NOT NULL,
    headphone_type    VARCHAR(40),
    wireless          BOOLEAN,
    anc               BOOLEAN,
    battery_hours     INTEGER CHECK (battery_hours IS NULL OR battery_hours >= 0),
    weight_grams      INTEGER CHECK (weight_grams IS NULL OR weight_grams > 0),
    foldable          BOOLEAN,
    bluetooth_version VARCHAR(20)
);

CREATE INDEX idx_products_brand_model ON products (brand_key, model_key);

CREATE TABLE listings (
    id                BIGSERIAL PRIMARY KEY,
    product_id        BIGINT       NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    source            VARCHAR(60)  NOT NULL,
    source_product_id VARCHAR(120) NOT NULL,
    title             VARCHAR(400) NOT NULL,
    price_amount      NUMERIC(12, 2) NOT NULL CHECK (price_amount >= 0),
    currency          VARCHAR(3)   NOT NULL,
    retrieved_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_listing_source UNIQUE (source, source_product_id)
);

CREATE INDEX idx_listings_product ON listings (product_id);

CREATE TABLE reviews (
    id         BIGSERIAL PRIMARY KEY,
    product_id BIGINT       NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    source     VARCHAR(60)  NOT NULL,
    rating     INTEGER      NOT NULL CHECK (rating BETWEEN 1 AND 5),
    body       VARCHAR(1000) NOT NULL
);

CREATE INDEX idx_reviews_product ON reviews (product_id);

CREATE TABLE match_flags (
    id           BIGSERIAL PRIMARY KEY,
    product_a_id BIGINT       NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    product_b_id BIGINT       NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    reason       VARCHAR(255) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

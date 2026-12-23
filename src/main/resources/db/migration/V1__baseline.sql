CREATE TABLE IF NOT EXISTS products (
    id BIGSERIAL PRIMARY KEY,
    product_name VARCHAR(255),
    input_type VARCHAR(255) NOT NULL,
    raw_ocr_text TEXT,
    ingredients JSONB,
    claims JSONB,
    composition JSONB,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS ai_reports (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL UNIQUE REFERENCES products(id),
    report TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL
);

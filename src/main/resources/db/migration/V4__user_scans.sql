CREATE TABLE IF NOT EXISTS user_scans (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    source VARCHAR(20) NOT NULL,
    scanned_at TIMESTAMP NOT NULL
);

CREATE INDEX ix_user_scans_user_id_scanned_at ON user_scans (user_id, scanned_at DESC);
CREATE INDEX ix_user_scans_product_id ON user_scans (product_id);

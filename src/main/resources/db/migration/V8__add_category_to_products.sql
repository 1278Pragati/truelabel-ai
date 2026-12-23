ALTER TABLE products ADD COLUMN IF NOT EXISTS category VARCHAR(255);
CREATE INDEX IF NOT EXISTS ix_products_category ON products (lower(category));

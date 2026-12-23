ALTER TABLE products ADD COLUMN IF NOT EXISTS source_url TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS ix_products_source_url ON products (source_url) WHERE source_url IS NOT NULL;

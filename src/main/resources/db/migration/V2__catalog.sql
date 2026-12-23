ALTER TABLE products ADD barcode VARCHAR(32), ADD content_hash VARCHAR(64), ADD updated_at TIMESTAMP;

CREATE UNIQUE INDEX ux_products_content_hash ON products(content_hash) WHERE content_hash IS NOT NULL;
CREATE INDEX ix_products_barcode ON products(barcode);
CREATE INDEX ix_products_name_lower ON products(lower(product_name));

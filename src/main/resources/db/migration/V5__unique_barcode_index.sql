-- Drop existing non-unique index on barcode
DROP INDEX IF EXISTS ix_products_barcode;

-- Create partial unique index on barcode where barcode is not null
CREATE UNIQUE INDEX ux_products_barcode ON products (barcode) WHERE barcode IS NOT NULL;

ALTER TABLE products ADD COLUMN IF NOT EXISTS category_normalized VARCHAR(255);

-- Backfill normalized category for existing products
UPDATE products
SET category_normalized = trim(regexp_replace(
        regexp_replace(
            lower(regexp_replace(category, '^en:', '')),
            '[-_]+', ' ', 'g'
        ),
        '\s+', ' ', 'g'
    ))
WHERE category IS NOT NULL;

-- Singularise simple plurals in backfill
UPDATE products
SET category_normalized = regexp_replace(category_normalized, 's$', '')
WHERE category_normalized IS NOT NULL
  AND category_normalized ~ '[a-z]{3,}s$'
  AND category_normalized !~ 'ss$';

-- Create index for normalized category queries
CREATE INDEX IF NOT EXISTS ix_products_category_normalized ON products (category_normalized);

-- Fix unused lower(category) index: Spring Data IgnoreCase generates upper(), so index upper(category)
CREATE INDEX IF NOT EXISTS ix_products_category_upper ON products (upper(category));

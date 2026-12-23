ALTER TABLE products ADD COLUMN IF NOT EXISTS declared_allergens JSONB DEFAULT '[]'::jsonb;

CREATE TABLE IF NOT EXISTS user_profiles (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    allergens JSONB NOT NULL DEFAULT '[]'::jsonb,
    diet_preference VARCHAR(20) NOT NULL DEFAULT 'NONE',
    conditions JSONB NOT NULL DEFAULT '[]'::jsonb,
    max_sugar_g_per_100g DOUBLE PRECISION,
    max_sodium_mg_per_100g DOUBLE PRECISION,
    max_sat_fat_g_per_100g DOUBLE PRECISION,
    updated_at TIMESTAMP NOT NULL
);

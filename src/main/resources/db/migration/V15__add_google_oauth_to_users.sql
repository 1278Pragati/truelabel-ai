-- Allow passwordless OAuth users while preserving BCrypt hashes for local accounts
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- Track federated Google identity and primary auth provider
ALTER TABLE users ADD COLUMN IF NOT EXISTS google_sub VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL';

CREATE UNIQUE INDEX IF NOT EXISTS ux_users_google_sub
    ON users (google_sub)
    WHERE google_sub IS NOT NULL;

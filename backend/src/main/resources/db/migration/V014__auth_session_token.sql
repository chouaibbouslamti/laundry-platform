-- V014 - Auth session token storage on users.
-- The identity auth endpoints store the SHA-256 hash of the current Bearer session token
-- directly on identity_users.token_hash. The column was referenced by the application code
-- but never created by an earlier migration.

ALTER TABLE identity_users ADD COLUMN token_hash text;

CREATE UNIQUE INDEX identity_users_token_hash_unique
    ON identity_users (token_hash)
    WHERE token_hash IS NOT NULL;

COMMENT ON COLUMN identity_users.token_hash IS 'SHA-256 hex digest of the current Bearer session token, or NULL when signed out.';

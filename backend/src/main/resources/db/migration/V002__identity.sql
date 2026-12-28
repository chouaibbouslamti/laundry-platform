-- V002 - Identity: users, roles (including the four admin subroles), addresses,
-- one-time-code challenges and server-side sessions.

CREATE TABLE identity_users (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    phone text,
    email text,
    display_name text NOT NULL,
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT identity_users_phone_or_email_check CHECK (phone IS NOT NULL OR email IS NOT NULL)
);
CREATE UNIQUE INDEX identity_users_phone_unique
    ON identity_users (phone)
    WHERE phone IS NOT NULL;
CREATE UNIQUE INDEX identity_users_email_unique
    ON identity_users (lower(email))
    WHERE email IS NOT NULL;

-- One account can hold several roles. Admins have one of the four subroles.
CREATE TABLE identity_user_roles (
    user_id uuid NOT NULL REFERENCES identity_users (id),
    role text NOT NULL,
    granted_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role),
    CONSTRAINT identity_user_roles_role_check CHECK (role IN (
        'CUSTOMER', 'PROVIDER', 'ADMIN_VERIFIER', 'ADMIN_SUPPORT',
        'ADMIN_FINANCE', 'ADMIN_SUPER_ADMIN'))
);

CREATE TABLE identity_addresses (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id uuid NOT NULL REFERENCES identity_users (id),
    label text NOT NULL,
    line1 text NOT NULL,
    line2 text,
    district text,
    city text NOT NULL,
    postal_code text,
    country_code char(2) NOT NULL DEFAULT 'MA',
    location geography(Point, 4326),
    is_default boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX identity_addresses_user_idx ON identity_addresses (user_id);
CREATE INDEX identity_addresses_location_idx ON identity_addresses USING gist (location);
CREATE UNIQUE INDEX identity_addresses_one_default_per_user
    ON identity_addresses (user_id)
    WHERE is_default;

CREATE TABLE identity_otp_challenges (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    phone text NOT NULL,
    purpose text NOT NULL,
    code_hash text NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    max_attempts integer NOT NULL DEFAULT 5,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT identity_otp_challenges_purpose_check CHECK (purpose IN ('LOGIN', 'PHONE_VERIFICATION')),
    CONSTRAINT identity_otp_challenges_attempts_check CHECK (attempts >= 0 AND attempts <= max_attempts)
);
CREATE INDEX identity_otp_challenges_phone_idx
    ON identity_otp_challenges (phone, created_at DESC);

CREATE TABLE identity_sessions (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id uuid NOT NULL REFERENCES identity_users (id),
    token_hash text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);
CREATE INDEX identity_sessions_user_idx ON identity_sessions (user_id);

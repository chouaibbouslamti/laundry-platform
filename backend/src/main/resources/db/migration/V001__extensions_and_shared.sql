-- V001 - Extensions and shared tables.
-- One Flyway migration stream for the whole monolith; tables are prefixed by
-- the module that owns them. See docs/data-model.md and ADR 016/017.

-- PostGIS provides geography/geometry columns for addresses and provider search.
CREATE EXTENSION IF NOT EXISTS postgis;

-- Versioned policy values. A new value is a new row; old rows are never edited.
CREATE TABLE shared_policy_versions (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    policy_key text NOT NULL,
    version integer NOT NULL,
    value jsonb NOT NULL,
    description text,
    effective_from timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT shared_policy_versions_key_version_unique UNIQUE (policy_key, version),
    CONSTRAINT shared_policy_versions_version_check CHECK (version > 0)
);

INSERT INTO shared_policy_versions (policy_key, version, value, description)
VALUES
    ('quotation_validity_hours', 1, '{"hours": 24}'::jsonb,
     'Quotation validity; asking a question does not pause it'),
    ('delivery_confirmation_hours', 1, '{"hours": 48}'::jsonb,
     'Customer has 48 hours to confirm delivery before admin review'),
    ('delivery_reminder_hours', 1, '{"hours": [12, 24]}'::jsonb,
     'Reminders sent 12 and 24 hours after handover'),
    ('dispute_window_hours', 1, '{"hours": 48}'::jsonb,
     'Dispute window after delivery'),
    ('weight_tolerance', 1, '{"percent": 5, "kg": 0.5}'::jsonb,
     'Lower verified weight tolerance: 5 percent or 0.5 kg, whichever is larger'),
    ('piece_threshold', 1, '{"pieces": 15}'::jsonb,
     'Piece count threshold used by intake checks');

-- Feature flags are rows, not environment-only switches.
CREATE TABLE shared_feature_flags (
    flag_key text PRIMARY KEY,
    enabled boolean NOT NULL DEFAULT false,
    description text,
    owner text,
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Transactional outbox for side effects that must leave the database reliably
-- (notifications, refunds). The worker is added in a later step.
CREATE TABLE shared_outbox_messages (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    topic text NOT NULL,
    payload jsonb NOT NULL,
    available_at timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    processed_at timestamptz,
    last_error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT shared_outbox_messages_attempts_check CHECK (attempts >= 0)
);
CREATE INDEX shared_outbox_messages_pending_idx
    ON shared_outbox_messages (available_at)
    WHERE processed_at IS NULL;

-- Idempotency-Key store (the web filter arrives with the API layer).
CREATE TABLE shared_idempotency_keys (
    idempotency_key text PRIMARY KEY,
    request_hash text NOT NULL,
    response_status integer,
    response_body jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL
);
CREATE INDEX shared_idempotency_keys_expires_at_idx
    ON shared_idempotency_keys (expires_at);

-- Generic append-only guard, attached to history rows: confirmations,
-- evidence, ledger lines, dispute events and audit events.
CREATE FUNCTION shared_reject_append_only_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '%.% rows are append-only and cannot be %',
        TG_TABLE_SCHEMA, TG_TABLE_NAME, lower(TG_OP)
        USING ERRCODE = '23514';
END;
$$;

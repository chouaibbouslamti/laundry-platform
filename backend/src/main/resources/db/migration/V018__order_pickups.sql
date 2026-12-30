-- V018 - Order pickup records with photo evidence and mutual confirmation
-- Provider submits count + photos, client confirms or requests adjustment
-- Once mutually confirmed, pickup is locked (immutable)

CREATE TABLE order_pickups (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL REFERENCES booking_requests (id) ON DELETE CASCADE,
    provider_user_id uuid NOT NULL,
    client_user_id uuid NOT NULL,

    -- Provider submission
    actual_count integer NOT NULL,
    unit text NOT NULL,
    photos jsonb NOT NULL,
    provider_notes text,
    provider_submitted_at timestamptz NOT NULL DEFAULT now(),

    -- Client response
    client_confirmed boolean NOT NULL DEFAULT false,
    client_count integer,
    client_notes text,
    client_responded_at timestamptz,

    -- Resolution
    final_count integer,
    status text NOT NULL DEFAULT 'PROVIDER_SUBMITTED'
        CHECK (status IN (
            'PROVIDER_SUBMITTED',
            'ADJUSTMENT_REQUESTED',
            'PROVIDER_REVIEWING',
            'DISPUTED',
            'LOCKED'
        )),
    locked_at timestamptz,

    -- Damage tracking
    damage_reported boolean NOT NULL DEFAULT false,
    damage_photos jsonb,
    damage_notes text,
    damage_liability text
        CHECK (damage_liability IN ('PROVIDER', 'CLIENT', 'DISPUTED', 'SPLIT')),

    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX order_pickups_order_idx ON order_pickups (order_id);
CREATE INDEX order_pickups_provider_idx ON order_pickups (provider_user_id, status);
CREATE INDEX order_pickups_client_idx ON order_pickups (client_user_id, status);
CREATE INDEX order_pickups_status_idx ON order_pickups (status);

-- Photos must be an array of objects with required fields
-- Example: [{"url": "/api/pickups/images/uuid", "item_number": 1, "timestamp": "2024-01-15T10:30:00Z", "description": "Shirt front"}]
COMMENT ON COLUMN order_pickups.photos IS 'Array of photo objects: url, item_number, timestamp, description';
COMMENT ON COLUMN order_pickups.damage_photos IS 'Array of photo objects for damage evidence';
-- V004 - Booking: laundry requests (with items, photos, slots and transport mode)
-- and versioned quotations with snapshotted prices.

CREATE TABLE booking_requests (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    customer_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    state text NOT NULL DEFAULT 'SUBMITTED',
    transport_mode text NOT NULL DEFAULT 'PICKUP_AND_DELIVERY',
    pickup_address_snapshot jsonb,
    instructions text,
    preferred_slot_start timestamptz,
    preferred_slot_end timestamptz,
    currency char(3) NOT NULL DEFAULT 'MAD',
    policy_version_id uuid,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT booking_requests_state_check CHECK (state IN
        ('SUBMITTED', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'EXPIRED', 'CONVERTED')),
    CONSTRAINT booking_requests_transport_mode_check CHECK (transport_mode IN
        ('PICKUP', 'DROP_OFF', 'PICKUP_AND_DELIVERY')),
    CONSTRAINT booking_requests_currency_check CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT booking_requests_slot_check CHECK
        (preferred_slot_start IS NULL OR preferred_slot_end IS NULL
            OR preferred_slot_end > preferred_slot_start)
);
CREATE INDEX booking_requests_customer_idx ON booking_requests (customer_id, created_at DESC);
CREATE INDEX booking_requests_provider_state_idx ON booking_requests (provider_id, state);

-- garment_category_code and service_type_code are snapshots of the two separate
-- provider catalog vocabularies; they are not foreign keys across modules.
CREATE TABLE booking_request_items (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    request_id uuid NOT NULL REFERENCES booking_requests (id),
    position integer NOT NULL,
    garment_category_code text NOT NULL,
    service_type_code text NOT NULL,
    description text,
    quantity numeric(10,3) NOT NULL DEFAULT 1,
    CONSTRAINT booking_request_items_unique UNIQUE (request_id, position),
    CONSTRAINT booking_request_items_position_check CHECK (position > 0),
    CONSTRAINT booking_request_items_quantity_check CHECK (quantity > 0)
);

CREATE TABLE booking_request_photos (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    request_id uuid NOT NULL REFERENCES booking_requests (id),
    position integer NOT NULL,
    storage_key text NOT NULL,
    content_type text NOT NULL,
    byte_size bigint NOT NULL,
    sha256 char(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT booking_request_photos_unique UNIQUE (request_id, position),
    CONSTRAINT booking_request_photos_position_check CHECK (position > 0),
    CONSTRAINT booking_request_photos_byte_size_check CHECK (byte_size > 0),
    CONSTRAINT booking_request_photos_sha256_check CHECK (sha256 ~ '^[0-9a-f]{64}$')
);

-- One row per quotation version. accepted_at is set when the state machine accepts.
CREATE TABLE booking_quotations (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    request_id uuid NOT NULL REFERENCES booking_requests (id),
    version_number integer NOT NULL,
    state text NOT NULL DEFAULT 'SENT',
    currency char(3) NOT NULL DEFAULT 'MAD',
    subtotal numeric(12,2) NOT NULL,
    total numeric(12,2) NOT NULL,
    valid_until timestamptz NOT NULL,
    pricing_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    service_address_snapshot jsonb,
    policy_version_id uuid,
    change_request_note text,
    accepted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT booking_quotations_version_unique UNIQUE (request_id, version_number),
    CONSTRAINT booking_quotations_version_number_check CHECK (version_number > 0),
    CONSTRAINT booking_quotations_state_check CHECK
        (state IN ('SENT', 'CHANGE_REQUESTED', 'SUPERSEDED', 'EXPIRED', 'REJECTED', 'ACCEPTED')),
    CONSTRAINT booking_quotations_currency_check CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT booking_quotations_amounts_check CHECK (subtotal >= 0 AND total >= 0)
);
-- Plan rule: at most one SENT quotation per request.
CREATE UNIQUE INDEX booking_quotations_one_sent_per_request
    ON booking_quotations (request_id)
    WHERE state = 'SENT';
CREATE INDEX booking_quotations_request_idx
    ON booking_quotations (request_id, version_number DESC);

-- Unit price, catalog codes and pricing_rule_version are copied (snapshot) so a
-- later price-rule change never rewrites an issued quotation.
CREATE TABLE booking_quotation_items (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    quotation_id uuid NOT NULL REFERENCES booking_quotations (id),
    position integer NOT NULL,
    garment_category_code text NOT NULL,
    service_type_code text NOT NULL,
    description text,
    quantity numeric(10,3) NOT NULL,
    unit text NOT NULL DEFAULT 'PIECE',
    unit_price numeric(12,2) NOT NULL,
    line_total numeric(12,2) NOT NULL,
    pricing_rule_version integer,
    CONSTRAINT booking_quotation_items_unique UNIQUE (quotation_id, position),
    CONSTRAINT booking_quotation_items_position_check CHECK (position > 0),
    CONSTRAINT booking_quotation_items_quantity_check CHECK (quantity > 0),
    CONSTRAINT booking_quotation_items_unit_check CHECK (unit IN ('PIECE', 'KG')),
    CONSTRAINT booking_quotation_items_amounts_check CHECK (unit_price >= 0 AND line_total >= 0),
    CONSTRAINT booking_quotation_items_rule_version_check CHECK
        (pricing_rule_version IS NULL OR pricing_rule_version > 0)
);

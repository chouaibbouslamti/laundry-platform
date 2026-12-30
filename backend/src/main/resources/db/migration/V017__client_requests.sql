-- V017 - Client laundry requests and provider quotes
-- Clients post requests with item count, service type, budget, location, deadline
-- Providers quote with their price; client accepts/declines

CREATE TABLE client_requests (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    client_user_id uuid NOT NULL REFERENCES identity_users (id) ON DELETE CASCADE,
    service_code text NOT NULL,
    item_count integer NOT NULL,
    unit text NOT NULL DEFAULT 'PIECE',
    budget_price numeric(12,2) NOT NULL,
    budget_currency char(3) NOT NULL DEFAULT 'MAD',
    pickup_location text NOT NULL,
    pickup_latitude double precision,
    pickup_longitude double precision,
    ready_by timestamptz,
    status text NOT NULL DEFAULT 'OPEN',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT client_requests_service_code_check CHECK
        (service_code IN ('WASH_AND_FOLD', 'WASH_AND_IRON', 'DRY_CLEAN', 'IRONING_ONLY')),
    CONSTRAINT client_requests_unit_check CHECK (unit IN ('PIECE', 'KG')),
    CONSTRAINT client_requests_item_count_check CHECK (item_count > 0),
    CONSTRAINT client_requests_budget_price_check CHECK (budget_price >= 0),
    CONSTRAINT client_requests_budget_currency_check CHECK (budget_currency ~ '^[A-Z]{3}$'),
    CONSTRAINT client_requests_status_check CHECK
        (status IN ('OPEN', 'QUOTED', 'ACCEPTED', 'EXPIRED', 'CANCELLED'))
);
CREATE INDEX client_requests_client_created_idx ON client_requests (client_user_id, created_at DESC);
CREATE INDEX client_requests_status_created_idx ON client_requests (status, created_at DESC);
CREATE INDEX client_requests_location_idx ON client_requests (pickup_latitude, pickup_longitude)
    WHERE pickup_latitude IS NOT NULL AND pickup_longitude IS NOT NULL;

CREATE TABLE client_request_quotes (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    request_id uuid NOT NULL REFERENCES client_requests (id) ON DELETE CASCADE,
    provider_user_id uuid NOT NULL REFERENCES identity_users (id) ON DELETE CASCADE,
    quoted_price numeric(12,2) NOT NULL,
    quoted_currency char(3) NOT NULL DEFAULT 'MAD',
    delivery_price numeric(12,2) NOT NULL DEFAULT 0,
    delivery_currency char(3) NOT NULL DEFAULT 'MAD',
    note text,
    status text NOT NULL DEFAULT 'PENDING',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT client_request_quotes_quoted_price_check CHECK (quoted_price >= 0),
    CONSTRAINT client_request_quotes_quoted_currency_check CHECK (quoted_currency ~ '^[A-Z]{3}$'),
    CONSTRAINT client_request_quotes_delivery_price_check CHECK (delivery_price >= 0),
    CONSTRAINT client_request_quotes_delivery_currency_check CHECK (delivery_currency ~ '^[A-Z]{3}$'),
    CONSTRAINT client_request_quotes_status_check CHECK
        (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'WITHDRAWN')),
    CONSTRAINT client_request_quotes_unique_provider_request UNIQUE (request_id, provider_user_id)
);
CREATE INDEX client_request_quotes_request_idx ON client_request_quotes (request_id, created_at);
CREATE INDEX client_request_quotes_provider_idx ON client_request_quotes (provider_user_id, created_at DESC);

-- Add delivery pricing to provider profiles
ALTER TABLE provider_profiles ADD COLUMN IF NOT EXISTS delivery_included boolean NOT NULL DEFAULT false;
ALTER TABLE provider_profiles ADD COLUMN IF NOT EXISTS delivery_price numeric(12,2);
ALTER TABLE provider_profiles ADD COLUMN IF NOT EXISTS delivery_currency char(3) DEFAULT 'MAD';
ALTER TABLE provider_profiles ADD CONSTRAINT provider_profiles_delivery_price_check
    CHECK (delivery_price IS NULL OR delivery_price >= 0);
ALTER TABLE provider_profiles ADD CONSTRAINT provider_profiles_delivery_currency_check
    CHECK (delivery_currency IS NULL OR delivery_currency ~ '^[A-Z]{3}$');
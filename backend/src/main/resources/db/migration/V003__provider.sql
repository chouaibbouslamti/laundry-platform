-- V003 - Provider profiles, verification, catalog, pricing rules, working hours
-- and versioned responsibility clauses.
-- Garment categories and service types are deliberately two separate tables.

CREATE TABLE provider_garment_categories (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    code text NOT NULL UNIQUE,
    name_fr text NOT NULL,
    name_ar text NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE provider_service_types (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    code text NOT NULL UNIQUE,
    name_fr text NOT NULL,
    name_ar text NOT NULL,
    description text,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO provider_garment_categories (code, name_fr, name_ar, sort_order) VALUES
    ('SHIRT', 'Chemise', 'قميص', 10),
    ('TROUSERS', 'Pantalon', 'بنطال', 20),
    ('DRESS', 'Robe', 'فستان', 30),
    ('JACKET', 'Veste', 'سترة', 40),
    ('COAT', 'Manteau', 'معطف', 50),
    ('BEDDING', 'Linge de maison', 'أغطية المنزل', 60),
    ('OTHER', 'Autre', 'أخرى', 99);

INSERT INTO provider_service_types (code, name_fr, name_ar, description) VALUES
    ('WASH_AND_FOLD', 'Lavage et pliage', 'غسيل وطي', 'Washed, dried and folded'),
    ('WASH_AND_IRON', 'Lavage et repassage', 'غسيل وكي', 'Washed, dried and ironed'),
    ('DRY_CLEAN', 'Nettoyage à sec', 'تنظيف جاف', 'Dry cleaning'),
    ('IRONING_ONLY', 'Repassage', 'كي فقط', 'Ironing only');

CREATE TABLE provider_profiles (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id uuid NOT NULL UNIQUE,
    business_name text NOT NULL,
    legal_name text,
    description text,
    phone text,
    city text NOT NULL,
    address_line text,
    location geography(Point, 4326),
    status text NOT NULL DEFAULT 'DRAFT',
    is_listable boolean NOT NULL DEFAULT false,
    max_daily_orders integer,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT provider_profiles_status_check CHECK
        (status IN ('DRAFT', 'PENDING_VERIFICATION', 'VERIFIED', 'REJECTED', 'SUSPENDED')),
    CONSTRAINT provider_profiles_listable_verified_check CHECK
        (NOT is_listable OR status = 'VERIFIED'),
    CONSTRAINT provider_profiles_max_daily_orders_check CHECK
        (max_daily_orders IS NULL OR max_daily_orders > 0)
);
CREATE INDEX provider_profiles_location_idx ON provider_profiles USING gist (location);
CREATE INDEX provider_profiles_city_status_idx ON provider_profiles (city, status);

CREATE TABLE provider_verifications (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    provider_id uuid NOT NULL REFERENCES provider_profiles (id),
    document_type text NOT NULL,
    storage_key text NOT NULL,
    sha256 char(64) NOT NULL,
    status text NOT NULL DEFAULT 'PENDING',
    reviewer_id uuid,
    reviewed_at timestamptz,
    rejection_reason text,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_verifications_document_type_check CHECK
        (document_type IN ('ID_CARD', 'COMMERCIAL_REGISTER', 'TAX_CERTIFICATE', 'SELFIE', 'OTHER')),
    CONSTRAINT provider_verifications_status_check CHECK
        (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT provider_verifications_sha256_check CHECK (sha256 ~ '^[0-9a-f]{64}$')
);
CREATE INDEX provider_verifications_provider_idx
    ON provider_verifications (provider_id, submitted_at DESC);

CREATE TABLE provider_offerings (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    provider_id uuid NOT NULL REFERENCES provider_profiles (id),
    garment_category_id uuid NOT NULL REFERENCES provider_garment_categories (id),
    service_type_id uuid NOT NULL REFERENCES provider_service_types (id),
    unit text NOT NULL DEFAULT 'PIECE',
    base_price numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT provider_offerings_unique UNIQUE (provider_id, garment_category_id, service_type_id),
    CONSTRAINT provider_offerings_unit_check CHECK (unit IN ('PIECE', 'KG')),
    CONSTRAINT provider_offerings_price_check CHECK (base_price >= 0),
    CONSTRAINT provider_offerings_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);

CREATE TABLE provider_pricing_rules (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    offering_id uuid NOT NULL REFERENCES provider_offerings (id),
    version integer NOT NULL,
    rule jsonb NOT NULL,
    effective_from timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_pricing_rules_version_unique UNIQUE (offering_id, version),
    CONSTRAINT provider_pricing_rules_version_check CHECK (version > 0)
);

CREATE TABLE provider_working_hours (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    provider_id uuid NOT NULL REFERENCES provider_profiles (id),
    day_of_week smallint NOT NULL,
    opens_at time NOT NULL,
    closes_at time NOT NULL,
    CONSTRAINT provider_working_hours_day_check CHECK (day_of_week BETWEEN 0 AND 6),
    CONSTRAINT provider_working_hours_range_check CHECK (closes_at > opens_at),
    CONSTRAINT provider_working_hours_unique UNIQUE (provider_id, day_of_week, opens_at)
);

CREATE TABLE provider_responsibility_clauses (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    version integer NOT NULL UNIQUE,
    text_fr text NOT NULL,
    text_ar text NOT NULL,
    effective_from timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_responsibility_clauses_version_check CHECK (version > 0)
);

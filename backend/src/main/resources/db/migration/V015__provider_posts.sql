-- V015 - Provider announcements ("posts"), announced services and prices, photos,
-- comments and "Clean" stars. Any provider profile (including DRAFT/unverified) can
-- publish; clients see a Verified badge only when the profile status is VERIFIED.

CREATE TABLE provider_posts (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    provider_id uuid NOT NULL REFERENCES provider_profiles (id) ON DELETE CASCADE,
    title text NOT NULL,
    bio text NOT NULL,
    location_label text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT provider_posts_title_check CHECK (char_length(btrim(title)) BETWEEN 1 AND 120),
    CONSTRAINT provider_posts_bio_check CHECK (char_length(btrim(bio)) BETWEEN 1 AND 2000),
    CONSTRAINT provider_posts_location_check CHECK
        (char_length(btrim(location_label)) BETWEEN 1 AND 200)
);
CREATE INDEX provider_posts_provider_created_idx
    ON provider_posts (provider_id, created_at DESC);
CREATE INDEX provider_posts_created_idx ON provider_posts (created_at DESC);

CREATE TABLE provider_post_services (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    post_id uuid NOT NULL REFERENCES provider_posts (id) ON DELETE CASCADE,
    service_code text,
    label text NOT NULL,
    price numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    unit text NOT NULL DEFAULT 'PIECE',
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_post_services_code_check CHECK
        (service_code IS NULL OR service_code IN
            ('WASH_AND_FOLD', 'WASH_AND_IRON', 'DRY_CLEAN', 'IRONING_ONLY')),
    CONSTRAINT provider_post_services_label_check CHECK
        (char_length(btrim(label)) BETWEEN 1 AND 80),
    CONSTRAINT provider_post_services_price_check CHECK (price >= 0),
    CONSTRAINT provider_post_services_currency_check CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT provider_post_services_unit_check CHECK (unit IN ('PIECE', 'KG'))
);
CREATE INDEX provider_post_services_post_idx ON provider_post_services (post_id, sort_order);

CREATE TABLE provider_post_images (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    post_id uuid NOT NULL REFERENCES provider_posts (id) ON DELETE CASCADE,
    content_type text NOT NULL,
    byte_size integer NOT NULL,
    image_data bytea NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_post_images_type_check CHECK
        (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT provider_post_images_size_check CHECK (byte_size BETWEEN 1 AND 3145728),
    CONSTRAINT provider_post_images_data_check CHECK (octet_length(image_data) = byte_size)
);
CREATE INDEX provider_post_images_post_idx ON provider_post_images (post_id, sort_order);

CREATE TABLE provider_post_comments (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    post_id uuid NOT NULL REFERENCES provider_posts (id) ON DELETE CASCADE,
    author_user_id uuid NOT NULL,
    author_name text NOT NULL,
    author_role text NOT NULL,
    body text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT provider_post_comments_body_check CHECK
        (char_length(btrim(body)) BETWEEN 1 AND 500),
    CONSTRAINT provider_post_comments_role_check CHECK
        (author_role IN ('CUSTOMER', 'PROVIDER', 'ADMIN'))
);
CREATE INDEX provider_post_comments_post_idx ON provider_post_comments (post_id, created_at);

CREATE TABLE provider_post_stars (
    post_id uuid NOT NULL REFERENCES provider_posts (id) ON DELETE CASCADE,
    user_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (post_id, user_id)
);

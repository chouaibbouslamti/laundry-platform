-- V011 - Step 6: durable event publication and actor-scoped idempotency.
--
-- 1. Actor key for shared_idempotency_keys so one user can never replay another user's
--    cached response by guessing the same key, plus response content type and completion time.
--
ALTER TABLE shared_idempotency_keys
    ADD COLUMN actor_key text NOT NULL DEFAULT 'anonymous',
    ADD COLUMN response_content_type text,
    ADD COLUMN completed_at timestamptz;

ALTER TABLE shared_idempotency_keys
    DROP CONSTRAINT shared_idempotency_keys_pkey,
    ADD CONSTRAINT shared_idempotency_keys_pkey PRIMARY KEY (actor_key, idempotency_key);

--
-- 2. Spring Modulith event publication registry (schema v2, PostgreSQL).
--    The application creates it here through Flyway instead of enabling Spring Modulith's
--    schema initializer, keeping one migration stream for every table.
--
CREATE TABLE event_publication
(
    id                     uuid NOT NULL,
    listener_id            text NOT NULL,
    event_type             text NOT NULL,
    serialized_event       text NOT NULL,
    publication_date       timestamptz NOT NULL,
    completion_date        timestamptz,
    status                 text,
    completion_attempts    integer,
    last_resubmission_date timestamptz,
    PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx
    ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx
    ON event_publication (completion_date);

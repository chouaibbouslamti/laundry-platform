-- V008 - Resolution: disputes with a counterparty response deadline,
-- compensation decisions and reviews with one provider reply.

CREATE TABLE resolution_disputes (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL,
    opened_by uuid NOT NULL,
    reason text NOT NULL,
    description text,
    status text NOT NULL DEFAULT 'OPEN',
    opened_at timestamptz NOT NULL DEFAULT now(),
    response_deadline timestamptz NOT NULL,
    responded_at timestamptz,
    resolved_at timestamptz,
    resolution_note text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT resolution_disputes_status_check CHECK (status IN
        ('OPEN', 'AWAITING_RESPONSE', 'UNDER_REVIEW', 'RESOLVED', 'REJECTED', 'WITHDRAWN')),
    CONSTRAINT resolution_disputes_deadline_check CHECK (response_deadline > opened_at)
);
CREATE UNIQUE INDEX resolution_disputes_one_active_per_order
    ON resolution_disputes (order_id)
    WHERE status IN ('OPEN', 'AWAITING_RESPONSE', 'UNDER_REVIEW');
CREATE INDEX resolution_disputes_order_idx ON resolution_disputes (order_id, opened_at DESC);

CREATE TABLE resolution_dispute_events (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    dispute_id uuid NOT NULL REFERENCES resolution_disputes (id),
    actor_id uuid,
    event_type text NOT NULL,
    note text,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX resolution_dispute_events_dispute_idx
    ON resolution_dispute_events (dispute_id, created_at);

CREATE TRIGGER resolution_dispute_events_append_only
    BEFORE UPDATE OR DELETE ON resolution_dispute_events
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

CREATE TABLE resolution_compensations (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    dispute_id uuid NOT NULL REFERENCES resolution_disputes (id),
    order_id uuid NOT NULL,
    amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    status text NOT NULL DEFAULT 'PROPOSED',
    approved_by uuid,
    ledger_posting_id uuid,
    created_at timestamptz NOT NULL DEFAULT now(),
    decided_at timestamptz,
    CONSTRAINT resolution_compensations_status_check CHECK
        (status IN ('PROPOSED', 'APPROVED', 'PAID', 'REJECTED')),
    CONSTRAINT resolution_compensations_amount_check CHECK (amount > 0),
    CONSTRAINT resolution_compensations_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX resolution_compensations_dispute_idx ON resolution_compensations (dispute_id);

CREATE TABLE resolution_reviews (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL,
    author_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    rating smallint NOT NULL,
    comment text,
    reply_text text,
    replied_at timestamptz,
    status text NOT NULL DEFAULT 'PUBLISHED',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT resolution_reviews_order_author_unique UNIQUE (order_id, author_id),
    CONSTRAINT resolution_reviews_rating_check CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT resolution_reviews_status_check CHECK (status IN ('PUBLISHED', 'HIDDEN')),
    CONSTRAINT resolution_reviews_reply_check CHECK
        ((reply_text IS NULL) = (replied_at IS NULL))
);
CREATE INDEX resolution_reviews_provider_idx ON resolution_reviews (provider_id, created_at DESC);

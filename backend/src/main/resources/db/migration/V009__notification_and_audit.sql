-- V009 - Notification and audit: outbound messages, in-app chat, and an
-- append-only audit trail.

CREATE TABLE notification_messages (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    user_id uuid NOT NULL,
    channel text NOT NULL,
    template_key text NOT NULL,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    status text NOT NULL DEFAULT 'PENDING',
    outbox_message_id uuid,
    sent_at timestamptz,
    read_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT notification_messages_channel_check CHECK
        (channel IN ('IN_APP', 'EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT notification_messages_status_check CHECK
        (status IN ('PENDING', 'SENT', 'FAILED', 'READ'))
);
CREATE INDEX notification_messages_user_idx
    ON notification_messages (user_id, created_at DESC);

CREATE TABLE notification_chat_threads (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE notification_chat_messages (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    thread_id uuid NOT NULL REFERENCES notification_chat_threads (id),
    sender_id uuid NOT NULL,
    body text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notification_chat_messages_thread_idx
    ON notification_chat_messages (thread_id, created_at);

-- Audit events are append-only history: UPDATE and DELETE are rejected even for
-- the table owner. Application-role privilege hardening is tracked separately.
CREATE TABLE audit_events (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    occurred_at timestamptz NOT NULL DEFAULT now(),
    actor_id uuid,
    actor_role text,
    module text NOT NULL,
    event_type text NOT NULL,
    aggregate_type text NOT NULL,
    aggregate_id uuid NOT NULL,
    order_id uuid,
    correlation_id uuid,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_events_aggregate_idx
    ON audit_events (aggregate_type, aggregate_id, occurred_at);
CREATE INDEX audit_events_order_idx ON audit_events (order_id, occurred_at);
CREATE INDEX audit_events_occurred_at_idx ON audit_events (occurred_at);

CREATE TRIGGER audit_events_append_only
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

-- V005 - Fulfilment: orders, transport legs, processing steps and incidents.
-- The order keeps state, hold, payment status and processing step in separate
-- columns, exactly like the pure LaundryOrder aggregate from Step 3.

CREATE TABLE fulfilment_orders (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    request_id uuid NOT NULL UNIQUE,
    quotation_id uuid NOT NULL UNIQUE,
    customer_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    state text NOT NULL DEFAULT 'AWAITING_COLLECTION',
    hold text NOT NULL DEFAULT 'NONE',
    payment_status text NOT NULL DEFAULT 'UNPAID',
    processing_step integer NOT NULL DEFAULT 0,
    currency char(3) NOT NULL DEFAULT 'MAD',
    quoted_amount numeric(12,2) NOT NULL,
    commission_rate numeric(5,4) NOT NULL,
    commission_policy_version integer NOT NULL DEFAULT 1,
    address_snapshot jsonb,
    completed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT fulfilment_orders_state_check CHECK (state IN (
        'AWAITING_COLLECTION', 'AWAITING_INTAKE', 'AWAITING_CONFIRMATION',
        'AWAITING_PRICE_APPROVAL', 'AWAITING_PROCESSING', 'IN_PROCESSING',
        'READY_FOR_RETURN', 'DELIVERED_PENDING', 'DELIVERY_UNCONFIRMED',
        'COMPLETED', 'RETURNING', 'CANCELLED')),
    CONSTRAINT fulfilment_orders_hold_check CHECK (hold IN ('NONE', 'DISPUTE', 'ADMIN')),
    CONSTRAINT fulfilment_orders_payment_status_check CHECK (payment_status IN ('UNPAID', 'PAID')),
    CONSTRAINT fulfilment_orders_currency_check CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT fulfilment_orders_amount_check CHECK (quoted_amount >= 0),
    CONSTRAINT fulfilment_orders_commission_rate_check CHECK (commission_rate BETWEEN 0 AND 1),
    CONSTRAINT fulfilment_orders_policy_version_check CHECK (commission_policy_version > 0),
    CONSTRAINT fulfilment_orders_step_check CHECK (processing_step >= 0),
    -- Database mirror of the pure aggregate invariants (defence in depth).
    CONSTRAINT fulfilment_orders_completed_paid_check CHECK
        (state <> 'COMPLETED' OR payment_status = 'PAID'),
    CONSTRAINT fulfilment_orders_paid_state_check CHECK (payment_status <> 'PAID' OR state IN
        ('READY_FOR_RETURN', 'DELIVERED_PENDING', 'DELIVERY_UNCONFIRMED', 'COMPLETED')),
    CONSTRAINT fulfilment_orders_step_state_check CHECK (processing_step = 0 OR state IN
        ('IN_PROCESSING', 'READY_FOR_RETURN', 'DELIVERED_PENDING', 'DELIVERY_UNCONFIRMED', 'COMPLETED'))
);
CREATE INDEX fulfilment_orders_customer_idx ON fulfilment_orders (customer_id, state);
CREATE INDEX fulfilment_orders_provider_state_idx ON fulfilment_orders (provider_id, state);

CREATE TABLE fulfilment_transport_legs (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL REFERENCES fulfilment_orders (id),
    leg_type text NOT NULL,
    state text NOT NULL DEFAULT 'PLANNED',
    mode text NOT NULL DEFAULT 'PROVIDER_COURIER',
    scheduled_start timestamptz,
    scheduled_end timestamptz,
    assignee_id uuid,
    failure_reason text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT fulfilment_transport_legs_unique UNIQUE (order_id, leg_type),
    CONSTRAINT fulfilment_transport_legs_type_check CHECK (leg_type IN ('PICKUP', 'DELIVERY')),
    CONSTRAINT fulfilment_transport_legs_state_check CHECK (state IN
        ('PLANNED', 'SCHEDULED', 'EN_ROUTE', 'ARRIVED', 'DONE', 'FAILED', 'CANCELLED')),
    CONSTRAINT fulfilment_transport_legs_mode_check CHECK (mode IN
        ('PROVIDER_COURIER', 'THIRD_PARTY_COURIER', 'CUSTOMER_DROP_OFF', 'CUSTOMER_PICKUP')),
    CONSTRAINT fulfilment_transport_legs_schedule_check CHECK
        (scheduled_start IS NULL OR scheduled_end IS NULL OR scheduled_end > scheduled_start)
);
CREATE INDEX fulfilment_transport_legs_order_idx ON fulfilment_transport_legs (order_id);

-- Processing steps are built from the accepted quotation; processing_step on the
-- order counts how many are done. Incidents can be attached to any step.
CREATE TABLE fulfilment_processing_steps (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL REFERENCES fulfilment_orders (id),
    step_number integer NOT NULL,
    service_type_code text NOT NULL,
    label text NOT NULL,
    status text NOT NULL DEFAULT 'PENDING',
    started_at timestamptz,
    completed_at timestamptz,
    CONSTRAINT fulfilment_processing_steps_unique UNIQUE (order_id, step_number),
    CONSTRAINT fulfilment_processing_steps_number_check CHECK (step_number > 0),
    CONSTRAINT fulfilment_processing_steps_status_check CHECK
        (status IN ('PENDING', 'IN_PROGRESS', 'DONE'))
);

CREATE TABLE fulfilment_incidents (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL REFERENCES fulfilment_orders (id),
    processing_step integer,
    reported_by uuid NOT NULL,
    description text NOT NULL,
    status text NOT NULL DEFAULT 'OPEN',
    resolution_note text,
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    CONSTRAINT fulfilment_incidents_step_check CHECK
        (processing_step IS NULL OR processing_step > 0),
    CONSTRAINT fulfilment_incidents_status_check CHECK
        (status IN ('OPEN', 'RESOLVED', 'DISMISSED'))
);
CREATE INDEX fulfilment_incidents_order_idx ON fulfilment_incidents (order_id, created_at);

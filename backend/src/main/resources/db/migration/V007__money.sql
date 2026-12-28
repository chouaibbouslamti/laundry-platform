-- V007 - Money: versioned commission policy, per-order commission snapshot,
-- cash payments, refunds through the outbox, double-entry ledger accounts and
-- lines, and provider earnings.
-- The ledger posting service and zero-sum property tests arrive in Step 5.

CREATE TABLE money_commission_policies (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    version integer NOT NULL UNIQUE,
    rate numeric(5,4) NOT NULL,
    effective_from timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT money_commission_policies_version_check CHECK (version > 0),
    CONSTRAINT money_commission_policies_rate_check CHECK (rate >= 0 AND rate <= 1)
);
INSERT INTO money_commission_policies (version, rate) VALUES (1, 0.1000);

CREATE TABLE money_order_commission_snapshots (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL UNIQUE,
    commission_policy_id uuid NOT NULL REFERENCES money_commission_policies (id),
    rate numeric(5,4) NOT NULL,
    base_amount numeric(12,2) NOT NULL,
    commission_amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT money_order_commission_snapshots_rate_check CHECK (rate >= 0 AND rate <= 1),
    CONSTRAINT money_order_commission_snapshots_amounts_check CHECK
        (base_amount >= 0 AND commission_amount >= 0),
    CONSTRAINT money_order_commission_snapshots_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX money_order_commission_snapshots_policy_idx
    ON money_order_commission_snapshots (commission_policy_id);

CREATE TABLE money_payments (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL UNIQUE,
    method text NOT NULL DEFAULT 'CASH',
    status text NOT NULL DEFAULT 'RECORDED',
    amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    recorded_by uuid,
    recorded_at timestamptz,
    external_ref text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT money_payments_method_check CHECK (method IN ('CASH', 'CARD', 'ONLINE')),
    CONSTRAINT money_payments_status_check CHECK
        (status IN ('PENDING', 'RECORDED', 'DISPUTED', 'REFUNDED')),
    CONSTRAINT money_payments_amount_check CHECK (amount > 0),
    CONSTRAINT money_payments_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);

CREATE TABLE money_refunds (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    payment_id uuid NOT NULL REFERENCES money_payments (id),
    order_id uuid NOT NULL,
    amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    reason text NOT NULL,
    status text NOT NULL DEFAULT 'REQUESTED',
    approved_by uuid,
    outbox_message_id uuid,
    created_at timestamptz NOT NULL DEFAULT now(),
    processed_at timestamptz,
    CONSTRAINT money_refunds_status_check CHECK
        (status IN ('REQUESTED', 'APPROVED', 'SENT', 'COMPLETED', 'REJECTED', 'FAILED')),
    CONSTRAINT money_refunds_amount_check CHECK (amount > 0),
    CONSTRAINT money_refunds_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX money_refunds_order_idx ON money_refunds (order_id);

CREATE TABLE money_ledger_accounts (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    code text NOT NULL UNIQUE,
    name text NOT NULL,
    kind text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT money_ledger_accounts_kind_check CHECK
        (kind IN ('ASSET', 'LIABILITY', 'REVENUE', 'EXPENSE', 'EQUITY'))
);
INSERT INTO money_ledger_accounts (code, name, kind) VALUES
    ('provider_receivable', 'Provider receivable (commission billed to provider)', 'ASSET'),
    ('platform_revenue', 'Platform commission revenue', 'REVENUE');

-- Each posting is the set of lines sharing posting_id; lines are append-only.
CREATE TABLE money_ledger_entries (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    posting_id uuid NOT NULL,
    account_id uuid NOT NULL REFERENCES money_ledger_accounts (id),
    direction text NOT NULL,
    amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    order_id uuid,
    description text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT money_ledger_entries_direction_check CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT money_ledger_entries_amount_check CHECK (amount > 0),
    CONSTRAINT money_ledger_entries_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX money_ledger_entries_posting_idx ON money_ledger_entries (posting_id);
CREATE INDEX money_ledger_entries_account_idx ON money_ledger_entries (account_id, created_at);

CREATE TRIGGER money_ledger_entries_append_only
    BEFORE UPDATE OR DELETE ON money_ledger_entries
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

CREATE TABLE money_earnings (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    provider_id uuid NOT NULL,
    order_id uuid NOT NULL UNIQUE,
    amount numeric(12,2) NOT NULL,
    currency char(3) NOT NULL DEFAULT 'MAD',
    status text NOT NULL DEFAULT 'PENDING',
    available_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT money_earnings_status_check CHECK (status IN ('PENDING', 'AVAILABLE', 'PAID_OUT')),
    CONSTRAINT money_earnings_amount_check CHECK (amount >= 0),
    CONSTRAINT money_earnings_currency_check CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX money_earnings_provider_idx ON money_earnings (provider_id, status);

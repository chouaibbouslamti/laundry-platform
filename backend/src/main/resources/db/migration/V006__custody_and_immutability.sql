-- V006 - Custody: custody records, inventory revisions with stable garment
-- references, dual confirmations, evidence metadata, return inspections, and
-- the database guards that make locked revisions immutable.

CREATE TABLE custody_records (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL UNIQUE,
    bag_seal text NOT NULL,
    declared_pieces integer NOT NULL,
    clause_version integer NOT NULL,
    responsibility_clause_snapshot jsonb NOT NULL DEFAULT '{}'::jsonb,
    opened_at timestamptz NOT NULL DEFAULT now(),
    closed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT custody_records_declared_pieces_check CHECK (declared_pieces > 0),
    CONSTRAINT custody_records_clause_version_check CHECK (clause_version > 0)
);

CREATE TABLE custody_revisions (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    custody_record_id uuid NOT NULL REFERENCES custody_records (id),
    revision_number integer NOT NULL,
    state text NOT NULL DEFAULT 'OPEN',
    submitted_by uuid NOT NULL,
    price_differs_from_quote boolean NOT NULL DEFAULT false,
    currency char(3) NOT NULL DEFAULT 'MAD',
    total_amount numeric(12,2) NOT NULL DEFAULT 0,
    note text,
    locked_at timestamptz,
    superseded_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT custody_revisions_number_unique UNIQUE (custody_record_id, revision_number),
    CONSTRAINT custody_revisions_number_check CHECK (revision_number > 0),
    CONSTRAINT custody_revisions_state_check CHECK
        (state IN ('OPEN', 'CONFIRMED_BY_CUSTOMER', 'CONFIRMED_BY_PROVIDER', 'LOCKED', 'SUPERSEDED')),
    CONSTRAINT custody_revisions_currency_check CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT custody_revisions_amount_check CHECK (total_amount >= 0)
);
-- Only one revision may await confirmation per custody record. A correction
-- supersedes the previous one in the same transaction before inserting the next.
CREATE UNIQUE INDEX custody_revisions_one_active_per_record
    ON custody_revisions (custody_record_id)
    WHERE state IN ('OPEN', 'CONFIRMED_BY_CUSTOMER', 'CONFIRMED_BY_PROVIDER');
CREATE INDEX custody_revisions_record_idx
    ON custody_revisions (custody_record_id, revision_number DESC);

-- garment_ref is the stable identity of one physical item across revisions.
CREATE TABLE custody_revision_items (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    revision_id uuid NOT NULL REFERENCES custody_revisions (id),
    garment_ref text NOT NULL,
    garment_category_code text NOT NULL,
    service_type_code text NOT NULL,
    quantity numeric(10,3) NOT NULL,
    unit text NOT NULL DEFAULT 'PIECE',
    condition_code text NOT NULL DEFAULT 'GOOD',
    condition_note text,
    unit_price numeric(12,2) NOT NULL DEFAULT 0,
    line_total numeric(12,2) NOT NULL DEFAULT 0,
    CONSTRAINT custody_revision_items_ref_unique UNIQUE (revision_id, garment_ref),
    CONSTRAINT custody_revision_items_quantity_check CHECK (quantity > 0),
    CONSTRAINT custody_revision_items_unit_check CHECK (unit IN ('PIECE', 'KG')),
    CONSTRAINT custody_revision_items_condition_check CHECK
        (condition_code IN ('GOOD', 'WORN', 'STAINED', 'TORN', 'DAMAGED', 'MISSING')),
    CONSTRAINT custody_revision_items_amounts_check CHECK (unit_price >= 0 AND line_total >= 0),
    CONSTRAINT custody_revision_items_ref_check CHECK (char_length(btrim(garment_ref)) > 0)
);
CREATE INDEX custody_revision_items_revision_idx ON custody_revision_items (revision_id);

CREATE TABLE custody_confirmations (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    revision_id uuid NOT NULL REFERENCES custody_revisions (id),
    party text NOT NULL,
    actor_id uuid NOT NULL,
    confirmed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT custody_confirmations_party_unique UNIQUE (revision_id, party),
    CONSTRAINT custody_confirmations_party_check CHECK (party IN ('CUSTOMER', 'PROVIDER'))
);

CREATE TABLE custody_evidence (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    custody_record_id uuid NOT NULL REFERENCES custody_records (id),
    revision_id uuid REFERENCES custody_revisions (id),
    kind text NOT NULL,
    storage_key text NOT NULL,
    content_type text NOT NULL,
    byte_size bigint NOT NULL,
    sha256 char(64) NOT NULL,
    captured_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT custody_evidence_kind_check CHECK
        (kind IN ('INTAKE_PHOTO', 'RETURN_PHOTO', 'DISCREPANCY_PHOTO', 'DOCUMENT', 'OTHER')),
    CONSTRAINT custody_evidence_byte_size_check CHECK (byte_size > 0),
    CONSTRAINT custody_evidence_sha256_check CHECK (sha256 ~ '^[0-9a-f]{64}$')
);
CREATE INDEX custody_evidence_record_idx ON custody_evidence (custody_record_id);

CREATE TABLE custody_return_inspections (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    order_id uuid NOT NULL UNIQUE,
    custody_record_id uuid NOT NULL REFERENCES custody_records (id),
    result text NOT NULL,
    notes text,
    inspected_by uuid NOT NULL,
    inspected_at timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT custody_return_inspections_result_check CHECK
        (result IN ('PASSED', 'FINDINGS', 'FAILED'))
);

CREATE TABLE custody_return_inspection_items (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    inspection_id uuid NOT NULL REFERENCES custody_return_inspections (id),
    garment_ref text NOT NULL,
    condition_code text NOT NULL,
    note text,
    missing boolean NOT NULL DEFAULT false,
    CONSTRAINT custody_return_inspection_items_unique UNIQUE (inspection_id, garment_ref),
    CONSTRAINT custody_return_inspection_items_condition_check CHECK
        (condition_code IN ('GOOD', 'WORN', 'STAINED', 'TORN', 'DAMAGED', 'MISSING'))
);

-- A revision already in LOCKED cannot be updated or deleted. The transition
-- into LOCKED is accepted only when both parties have confirmations.
CREATE FUNCTION custody_guard_revision_write() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.state = 'LOCKED' THEN
            RAISE EXCEPTION 'custody revision % cannot be created already locked', NEW.id
                USING ERRCODE = '23514';
        END IF;
        RETURN NEW;
    END IF;

    IF TG_OP = 'DELETE' THEN
        IF OLD.state = 'LOCKED' THEN
            RAISE EXCEPTION 'custody revision % is locked and cannot be deleted', OLD.id
                USING ERRCODE = '23514';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.state = 'LOCKED' THEN
        RAISE EXCEPTION 'custody revision % is locked and cannot be changed', OLD.id
            USING ERRCODE = '23514';
    END IF;

    IF NEW.state = 'LOCKED' AND OLD.state <> 'LOCKED' THEN
        IF (SELECT count(DISTINCT c.party)
              FROM custody_confirmations c
             WHERE c.revision_id = NEW.id) <> 2 THEN
            RAISE EXCEPTION 'custody revision % can only be locked after both parties confirmed', NEW.id
                USING ERRCODE = '23514';
        END IF;
        NEW.locked_at := COALESCE(NEW.locked_at, now());
    END IF;

    IF NEW.state = 'SUPERSEDED' AND OLD.state <> 'SUPERSEDED' THEN
        NEW.superseded_at := COALESCE(NEW.superseded_at, now());
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER custody_revisions_guard
    BEFORE INSERT OR UPDATE OR DELETE ON custody_revisions
    FOR EACH ROW EXECUTE FUNCTION custody_guard_revision_write();

-- Children of a locked revision (items and confirmations) cannot be inserted,
-- updated, deleted or moved to another revision.
CREATE FUNCTION custody_guard_revision_child_write() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    target_revision uuid;
    revision_state text;
BEGIN
    IF TG_OP = 'DELETE' THEN
        target_revision := OLD.revision_id;
    ELSE
        target_revision := NEW.revision_id;
    END IF;

    SELECT state INTO revision_state FROM custody_revisions WHERE id = target_revision;
    IF revision_state = 'LOCKED' THEN
        RAISE EXCEPTION 'custody revision % is locked; its children cannot be changed', target_revision
            USING ERRCODE = '23514';
    END IF;

    IF TG_OP = 'UPDATE' AND OLD.revision_id IS DISTINCT FROM NEW.revision_id THEN
        RAISE EXCEPTION 'a child row cannot be moved to another custody revision'
            USING ERRCODE = '23514';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER custody_revision_items_guard
    BEFORE INSERT OR UPDATE OR DELETE ON custody_revision_items
    FOR EACH ROW EXECUTE FUNCTION custody_guard_revision_child_write();

CREATE TRIGGER custody_confirmations_child_guard
    BEFORE INSERT OR UPDATE OR DELETE ON custody_confirmations
    FOR EACH ROW EXECUTE FUNCTION custody_guard_revision_child_write();

-- Confirmations and evidence are history: append-only.
CREATE TRIGGER custody_confirmations_append_only
    BEFORE UPDATE OR DELETE ON custody_confirmations
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

CREATE TRIGGER custody_evidence_append_only
    BEFORE UPDATE OR DELETE ON custody_evidence
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

-- V010 - Money integrity guards: commission snapshots are immutable, and every
-- ledger posting must balance per currency at commit time.
-- V007 created the tables and the append-only guard on ledger lines; the two
-- guards below close the remaining gaps that raw SQL could exploit.

CREATE TRIGGER money_order_commission_snapshots_append_only
    BEFORE UPDATE OR DELETE ON money_order_commission_snapshots
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

-- A posting is the set of lines sharing one posting_id. The trigger is a
-- constraint trigger deferred to COMMIT, so lines can be inserted one by one
-- inside a transaction and are checked once the whole posting is complete.
CREATE FUNCTION money_ledger_assert_posting_balanced() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    debit_total numeric;
    credit_total numeric;
    currency_count integer;
BEGIN
    SELECT
        COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0),
        COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0),
        COUNT(DISTINCT currency)
    INTO debit_total, credit_total, currency_count
    FROM money_ledger_entries
    WHERE posting_id = NEW.posting_id;

    IF currency_count <> 1 THEN
        RAISE EXCEPTION 'Ledger posting % must use exactly one currency, found %',
            NEW.posting_id, currency_count
            USING ERRCODE = '23514';
    END IF;
    IF debit_total <> credit_total THEN
        RAISE EXCEPTION 'Ledger posting % is unbalanced: debit % <> credit %',
            NEW.posting_id, debit_total, credit_total
            USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER money_ledger_entries_balanced
    AFTER INSERT ON money_ledger_entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION money_ledger_assert_posting_balanced();

CREATE INDEX money_ledger_entries_order_idx
    ON money_ledger_entries (order_id)
    WHERE order_id IS NOT NULL;

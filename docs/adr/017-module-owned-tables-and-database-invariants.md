# ADR 017 - Module-owned tables and database-enforced invariants

- **Status:** Accepted
- **Date:** 2026-12-27
- **Plan reference:** Phase 1 item 1 (baseline migrations including every table missing
  from section 3); section 4 data and storage rules (module-prefixed tables, explicit
  locks/triggers/partial indexes, ledger append-only, evidence retention); section 3
  invariant: locked inventory revisions are immutable; trust-first product principle.

## Context

The modular monolith has enforced Java module boundaries, but all modules share one
PostgreSQL database. The trust proposition depends on the custody record and the ledger:
a locked inventory revision must never change, confirmations must be genuine, money
lines must be append-only, and at most one sent quotation or active dispute may exist.
Application code, admin scripts, or a future bug can all issue SQL, so Java-side rules
alone are not enough.

At the same time, we want to keep the option to extract a module later and we do not
want foreign-key chains that couple unrelated modules' lifecycles.

## Decision

1. **Table names carry their owning module prefix.** `booking_*`, `fulfilment_*`,
   `custody_*`, `money_*`, `identity_*`, `provider_*`, `resolution_*`, `notification_*`,
   `audit_*`, `shared_*`. Only the owning module's code touches those tables. The
   database schema is documented in [`docs/data-model.md`](../data-model.md).
2. **Foreign keys only inside a module.** A foreign key is allowed when both tables are
   owned by the same module (for example `booking_request_items.request_id` →
   `booking_requests.id` or `custody_confirmations.revision_id` → `custody_revisions.id`).
   References to another module's aggregate (for example `fulfilment_orders.request_id`,
   `custody_records.order_id`, `money_payments.order_id`) are opaque UUIDs without a
   foreign key; the owning module is responsible for their existence and the workflow
   creates them in order.
3. **Constraints as executable documentation.**
   - Every state/enum text column has a named `CHECK` listing the canonical vocabulary
     from `docs/state-catalogue.md`.
   - Cross-field invariants are `CHECK`s too: paid-before-completed, payment only in
     late order states, processing step only after processing started, listable provider
     must be verified, positive amounts, uppercase three-letter currency, ordered
     time windows, paired review reply fields.
   - Partial unique indexes express "at most one active/sent/default/current row": one
     `SENT` quotation per request, one active inventory revision per custody record, one
     confirmation per party per revision, one default address per user, one active
     dispute per order.
4. **Triggers protect history and locked custody data.**
   - `shared_reject_append_only_mutation()` rejects `UPDATE` and `DELETE` on audit
     events, ledger entries, custody confirmations, custody evidence and dispute events.
   - `custody_guard_revision_write()` rejects creating a revision in `LOCKED`, rejects
     any update or delete of a `LOCKED` revision, requires two distinct party
     confirmations before entering `LOCKED`, and stamps `locked_at` / `superseded_at`.
   - `custody_guard_revision_child_write()` rejects inserting, updating, deleting or
     moving items and confirmations of a `LOCKED` revision; combined with the append-only
     trigger, confirmations can never be changed once written.
   - All custom guards raise SQLSTATE `23514` (`check_violation`), so they look like
     constraint failures to JDBC clients and map to Spring's
     `DataIntegrityViolationException`.
5. **Explicit concurrency control.** Mutable aggregates have an optimistic `version`
   column; multi-step read-modify-write transitions lock the aggregate row with
   `SELECT ... FOR UPDATE` inside a Spring transaction. Database checks are the last
   line of defence behind the pure state machines, never a replacement for them.
6. **Defaults that encode plan rules.** UUIDv7 primary keys via PostgreSQL 18
   `uuidv7()`; `timestamptz` for time; `numeric(12,2)` + `char(3)` currency for money;
   default policy values seeded as versioned rows (commission 10 %, quotation validity
   24 h, delivery confirmation 48 h, reminders 12 h/24 h, dispute window 48 h, weight
   tolerance 5 % / 0.5 kg, piece threshold 15); separate garment-category and
   service-type catalogues; commission rate snapshotted per order.

## Consequences

- Critical invariants hold even if application code forgets to check them; integration
  tests prove each one by issuing raw SQL against PostgreSQL.
- Some rules are deliberately duplicated (Java state machines + SQL checks). The
  integration tests and the state catalogue are the tie-breaker; a change to a rule must
  change both the machine and a new migration.
- A missing cross-module foreign key means workflows must create/validate references in
  the right order (for example custody record after order exists). Module APIs and
  tests cover this; the benefit is no database-level coupling between modules.
- Locked revisions are immutable at row level: corrections insert a new revision and
  supersede the old one, matching the domain rule "never change what someone already
  agreed to".
- Triggers make ad-hoc data fixes harder; any emergency intervention must be a reviewed
  migration or explicit superuser procedure.
- Application-role privileges and row-level security are deferred: locally the single
  database role is a superuser, so triggers are the enforcement mechanism for now. A
  dedicated migration role and restricted runtime role (and RLS where planned, ADR 010)
  will harden this later.

## Alternatives rejected

- **Database per module.** Operationally heavier and unnecessary for one host and one
  deployable; module prefixes and code boundaries give most of the isolation at this
  stage.
- **Foreign keys across modules.** Would couple table lifecycles and migration order,
  and make a later extraction harder. Opaque UUIDs plus module-owned validation keep
  boundaries clean.
- **Enforcing everything only in Java.** A bug, an admin script or a manual update could
  corrupt custody or ledger history; the trust promise requires defence in depth.
- **Hibernate schema generation.** Cannot express partial unique indexes, PL/pgSQL
  triggers, PostGIS types or named check constraints cleanly, and would drift from the
  reviewed SQL.
- **Soft updates for locked revisions.** Updating a locked row and keeping an "is
  deleted/revised" flag breaks the immutability promise; new revisions are the only
  legal correction.

## Follow-ups

- Separate migration/application database roles and least-privilege grants.
- Ledger posting service with zero-sum invariants (Step 5).
- Retention and archival policy for audit/evidence metadata.
- Add deadlock retry/backoff once workflows touch several aggregates per transaction.

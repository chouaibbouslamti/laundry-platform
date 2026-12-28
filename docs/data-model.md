# Data model

This is the reference for the PostgreSQL 18 + PostGIS schema created in Step 4 and
extended in Step 5. The migrations under `backend/src/main/resources/db/migration/` are
the executable source of truth; this document explains **why** the tables look the way
they do. The decisions behind it are recorded in
[ADR 016](adr/016-sql-first-persistence-and-testcontainers.md),
[ADR 017](adr/017-module-owned-tables-and-database-invariants.md) and
[ADR 018](adr/018-exact-money-and-double-entry-ledger.md).

> Status after Step 7: all baseline tables for every module exist and are created by
> Flyway at application startup (11 migrations; `V010` adds money integrity guards,
> not tables; `V011` adds idempotency key table; provider catalog and order‑creation
> tables added in V003/V004/V006 schema). Persistence adapters and integration tests
> exist for the aggregates already modelled as pure state machines in Step 3 (booking
> requests, quotations, orders, transport legs, custody records and inventory revisions)
> and for the Step 5 money flow: commission snapshots are written when an order is
> created, cash payments are recorded once per order, and positive commissions are
> posted to the double-entry ledger. The provider registration and quotation‑to‑order
> bridge (Step 7) integrates the booking and custody modules.

---

## 1. Principles

1. **One database, one Flyway stream.** The modular monolith deploys as one process and
   owns one schema (`public`). The baseline migrations are numbered `V001` … `V009`
   (`V001` covers extensions and shared tables; later numbers cover one module or a
   closely related pair), and `V010` adds the Step 5 money integrity guards.
2. **Module-owned tables.** Every table starts with the prefix of the module that owns
   it: `shared_`, `identity_`, `provider_`, `booking_`, `fulfilment_`, `custody_`,
   `money_`, `resolution_`, `notification_`, `audit_`. A module never reads another
   module's tables; it calls the other module's public API or reacts to its events.
3. **No cross-module foreign keys.** A column such as `fulfilment_orders.customer_id` or
   `custody_records.order_id` is an opaque UUID owned by another module. Foreign keys
   are used **inside** a module (`booking_request_items.request_id →
   booking_requests.id`). This keeps modules independently extractable later while the
   single deployable stays simple.
4. **The database is a second line of defence.** The pure state machines decide
   transitions in Java; `CHECK` constraints, partial unique indexes and triggers repeat
   the critical invariants so a bug or a manual SQL statement cannot silently corrupt
   custody or money data.
5. **Conventions for every table.**
   - Primary keys: `uuid PRIMARY KEY DEFAULT uuidv7()` (PostgreSQL 18 built-in; UUIDv7 is
     time-ordered, which keeps index inserts sequential).
   - Time: `timestamptz` everywhere; the application interprets instants in UTC.
   - Money: `numeric(12,2)` plus `char(3)` ISO currency (default `MAD`) with a
     `^[A-Z]{3}$` check. Never floating point.
   - Quantities: `numeric(10,3)` (piece counts or kilograms).
   - State vocabularies: `text` with a named `CHECK` listing the canonical values from
     [`state-catalogue.md`](state-catalogue.md).
   - Mutable aggregates carry `version bigint NOT NULL DEFAULT 0` for optimistic locking.
   - Snapshots (prices, addresses, policy values) are `jsonb` columns so a later change
     to a policy or catalogue never rewrites what the parties already agreed to.
   - Mutable rows have `created_at` / `updated_at`; default `now()`.

---

## 2. Migrations and tables

| Migration | Owner | Tables |
|---|---|---|
| `V001__extensions_and_shared.sql` | shared | `shared_policy_versions`, `shared_feature_flags`, `shared_outbox_messages`, `shared_idempotency_keys` |
| `V002__identity.sql` | identity | `identity_users`, `identity_user_roles`, `identity_addresses`, `identity_otp_challenges`, `identity_sessions` |
| `V003__provider.sql` | provider | `provider_garment_categories`, `provider_service_types`, `provider_profiles`, `provider_verifications`, `provider_offerings`, `provider_pricing_rules`, `provider_working_hours`, `provider_responsibility_clauses` |
| `V004__booking.sql` | booking | `booking_requests`, `booking_request_items`, `booking_request_photos`, `booking_quotations`, `booking_quotation_items` |
| `V005__fulfilment.sql` | fulfilment | `fulfilment_orders`, `fulfilment_transport_legs`, `fulfilment_processing_steps`, `fulfilment_incidents` |
| `V006__custody_and_immutability.sql` | custody | `custody_records`, `custody_revisions`, `custody_revision_items`, `custody_confirmations`, `custody_evidence`, `custody_return_inspections`, `custody_return_inspection_items` |
| `V007__money.sql` | money | `money_commission_policies`, `money_order_commission_snapshots`, `money_payments`, `money_refunds`, `money_ledger_accounts`, `money_ledger_entries`, `money_earnings` |
| `V008__resolution.sql` | resolution | `resolution_disputes`, `resolution_dispute_events`, `resolution_compensations`, `resolution_reviews` |
| `V009__notification_and_audit.sql` | notification, audit | `notification_messages`, `notification_chat_threads`, `notification_chat_messages`, `audit_events` |
| `V010__money_integrity_guards.sql` | money | no new tables: append-only trigger on `money_order_commission_snapshots`, deferred balancing constraint trigger on `money_ledger_entries`, partial index `money_ledger_entries_order_idx` |

Those 10 migrations create **48 module tables**. PostgreSQL also contains
`spatial_ref_sys` (created by PostGIS) and `flyway_schema_history` (created by Flyway),
for 50 base tables on a fresh database.

### 2.1 Shared (`V001`)

- `shared_policy_versions` – versioned JSONB policy values (`policy_key`, `version`,
  `value`, `description`, `effective_from`). A new value is a new row; old rows are never
  edited. Seeds the default policy values from the plan (section 6.1).
- `shared_feature_flags` – flags are data (`flag_key`, `enabled`, `owner`), not only
  environment variables.
- `shared_outbox_messages` – transactional outbox for side effects that must leave the
  database reliably (notifications, refunds). The worker arrives in a later step. A
  partial index covers only pending rows (`WHERE processed_at IS NULL`).
- `shared_idempotency_keys` – stores `Idempotency-Key` → request hash and cached response;
  the web filter that uses it arrives with the API.
- Function `shared_reject_append_only_mutation()` – generic trigger function used by
  append-only history tables.

### 2.2 Identity (`V002`)

- `identity_users` – one row per account; phone and/or email required (unique partial
  indexes, email compared lower-cased), `is_active`, optimistic `version`.
- `identity_user_roles` – many roles per user. Admins hold one of the four subroles from
  the plan: `ADMIN_VERIFIER`, `ADMIN_SUPPORT`, `ADMIN_FINANCE`, `ADMIN_SUPER_ADMIN`.
- `identity_addresses` – addresses with optional PostGIS `geography(Point, 4326)` and a
  GiST index for proximity search; at most one default address per user (partial unique
  index on `user_id WHERE is_default`).
- `identity_otp_challenges` – phone OTP per purpose (`LOGIN`, `PHONE_VERIFICATION`), only
  the hash is stored, attempts are bounded (`attempts <= max_attempts`), `expires_at`,
  `consumed_at`.
- `identity_sessions` – server-side sessions; only `token_hash` is stored, with expiry
  and revocation timestamps.

### 2.3 Provider (`V003`)

- `provider_garment_categories` and `provider_service_types` – two separate catalogue
  tables on purpose (a shirt is not a service; dry-clean is not a garment). Seeded with
  French and Arabic names.
- `provider_profiles` – business profile, city, optional PostGIS point with GiST index,
  verification `status` (`DRAFT`, `PENDING_VERIFICATION`, `VERIFIED`, `REJECTED`,
  `SUSPENDED`). A provider can only be `is_listable` while `VERIFIED` (check
  constraint). `max_daily_orders` is optional but must be positive.
- `provider_verifications` – submitted documents (type, object-storage key, SHA-256,
  review decision). A SHA-256 check enforces the 64-hex format.
- `provider_offerings` – one price per provider × garment category × service type, unit
  (`PIECE` or `KG`), currency, active flag.
- `provider_pricing_rules` – versioned JSONB pricing rules per offering.
- `provider_working_hours` – day of week 0–6 with an opening window (`closes_at >
  opens_at`).
- `provider_responsibility_clauses` – versioned legal text (FR/AR) shown before intake.
  The version used is snapshotted on a custody record.

### 2.4 Booking (`V004`)

- `booking_requests` – customer's declaration to one provider: state (`SUBMITTED`,
  `ACCEPTED`, `DECLINED`, `CANCELLED`, `EXPIRED`, `CONVERTED`), transport mode (`PICKUP`,
  `DROP_OFF`, `PICKUP_AND_DELIVERY`), address snapshot, instructions, optional preferred
  slot (end must be after start), currency, policy version, optimistic `version`.
- `booking_request_items` – item lines by **catalogue codes** (garment category and
  service type are snapshot strings, not cross-module foreign keys): description,
  quantity.
- `booking_request_photos` – photo metadata (storage key, content type, byte size,
  SHA-256) — the bytes live in the object store, not in PostgreSQL.
- `booking_quotations` – one row per quotation **version** for a request:
  `version_number`, state (`SENT`, `CHANGE_REQUESTED`, `SUPERSEDED`, `EXPIRED`,
  `REJECTED`, `ACCEPTED`), currency, subtotal, total, `valid_until`, `pricing_snapshot`,
  `service_address_snapshot`, optional `policy_version_id`, change-request note,
  `accepted_at`, optimistic `version`. The partial unique index
  `booking_quotations_one_sent_per_request` allows **at most one `SENT` quotation per
  request**. A new version supersedes the previous one in the same transaction.
- `booking_quotation_items` – item lines with snapshotted `unit_price`, `line_total`,
  unit and `pricing_rule_version`. Later catalogue or pricing changes never rewrite an
  issued quotation.

### 2.5 Fulfilment (`V005`)

- `fulfilment_orders` – order aggregate with four separate concerns, matching
  `LaundryOrder`: `state` (the 12 canonical order states), `hold` (`NONE`, `DISPUTE`,
  `ADMIN`), `payment_status` (`UNPAID`, `PAID`), `processing_step` (>= 0). Also
  `request_id` and `quotation_id` (opaque ids, unique), customer/provider ids, currency,
  `quoted_amount`, `commission_rate` (plus `commission_policy_version`), address snapshot,
  `completed_at`, optimistic `version`. Database checks repeat the pure aggregate
  invariants:
  - `state = 'COMPLETED'` implies `payment_status = 'PAID'`;
  - `payment_status = 'PAID'` is only allowed in `READY_FOR_RETURN`,
    `DELIVERED_PENDING`, `DELIVERY_UNCONFIRMED`, `COMPLETED`;
  - `processing_step > 0` is only allowed from `IN_PROCESSING` onward (`IN_PROCESSING`,
    `READY_FOR_RETURN`, `DELIVERED_PENDING`, `DELIVERY_UNCONFIRMED`, `COMPLETED`).
    Cancellation is only possible before processing starts, so `RETURNING` and
    `CANCELLED` always have `processing_step = 0`; this mirrors the pure machine, which
    does not accept `CANCEL` in `IN_PROCESSING`.
- `fulfilment_transport_legs` – at most one `PICKUP` and one `DELIVERY` leg per order
  (unique `(order_id, leg_type)`), own state machine, mode (`PROVIDER_COURIER`,
  `THIRD_PARTY_COURIER`, `CUSTOMER_DROP_OFF`, `CUSTOMER_PICKUP`), schedule, assignee,
  failure reason, optimistic `version`.
- `fulfilment_processing_steps` – ordered steps derived from the accepted quotation, with
  status (`PENDING`, `IN_PROGRESS`, `DONE`) and timestamps.
- `fulfilment_incidents` – problems reported during processing or transport, optionally
  tied to a step number.

### 2.6 Custody (`V006`)

- `custody_records` – one per order (`order_id` unique), opened at collection: bag seal,
  declared piece count (> 0), responsibility-clause version and snapshot, `opened_at`,
  `closed_at`.
- `custody_revisions` – versioned inventory for one custody record: `revision_number`,
  state (`OPEN`, `CONFIRMED_BY_CUSTOMER`, `CONFIRMED_BY_PROVIDER`, `LOCKED`,
  `SUPERSEDED`), `submitted_by`, `price_differs_from_quote`, currency, `total_amount`,
  note, `locked_at`, `superseded_at`, optimistic `version`. A partial unique index allows
  only one revision per custody record in an active (not locked/superseded) state.
- `custody_revision_items` – the physical items of one revision. `garment_ref` is the
  **stable identity of a physical garment across revisions** (unique within a revision),
  with garment category code, service type code, quantity, unit, condition code
  (`GOOD`, `WORN`, `STAINED`, `TORN`, `DAMAGED`, `MISSING`), condition note, unit price
  and line total.
- `custody_confirmations` – one row per confirming party per revision (`CUSTOMER` or
  `PROVIDER`; unique `(revision_id, party)`), actor and timestamp. Append-only.
- `custody_evidence` – evidence metadata per custody record and optionally per revision:
  kind (`INTAKE_PHOTO`, `RETURN_PHOTO`, `DISCREPANCY_PHOTO`, `DOCUMENT`, `OTHER`),
  storage key, content type, byte size, SHA-256, capture time. Append-only.
- `custody_return_inspections` / `custody_return_inspection_items` – return inspection
  result (`PASSED`, `FINDINGS`, `FAILED`) and per-garment findings (`missing` flag,
  condition, note).

### 2.7 Money (`V007`, guards in `V010`)

- `money_commission_policies` – versioned commission rate (`numeric(5,4)` between 0 and
  1). Version 1 is seeded with `0.1000` (10 %). Step 5 reads the current version when an
  order is created; a rate change is a new row, never an edit.
- `money_order_commission_snapshots` – the commission policy version, rate, base amount,
  rounded commission and currency copied onto an order when it is created, so a later
  rate change never changes old orders. Step 5 writes this row in the same transaction as
  the order (`OrderCreated` → `ApplyCommission`). `V010` adds the
  `money_order_commission_snapshots_append_only` trigger, so `UPDATE` and `DELETE` are
  rejected even for the table owner.
- `money_payments` – one payment row per order (`order_id` unique): method (`CASH`,
  `CARD`, `ONLINE`), status (`PENDING`, `RECORDED`, `DISPUTED`, `REFUNDED`), positive
  amount, currency, recorder, external reference. Step 5 writes a single `CASH` /
  `RECORDED` row per order together with the order's move to `PAID`.
- `money_refunds` – refund request linked to a payment, amount, reason, status
  (`REQUESTED`, `APPROVED`, `SENT`, `COMPLETED`, `REJECTED`, `FAILED`), optional outbox
  message id.
- `money_ledger_accounts` – chart of accounts (`ASSET`, `LIABILITY`, `REVENUE`, `EXPENSE`,
  `EQUITY`). Seeded with `provider_receivable` (asset: commission owed by the provider)
  and `platform_revenue` (revenue). Cash-first rule from the plan: because the provider
  holds the cash, the ledger books a receivable from the provider rather than provider
  earnings.
- `money_ledger_entries` – append-only journal lines grouped by `posting_id`: account,
  direction (`DEBIT`/`CREDIT`), positive amount, currency, optional order and description.
  Triggers reject `UPDATE` and `DELETE` (Step 4). `V010` adds the deferred constraint
  trigger `money_ledger_entries_balanced`, which checks at `COMMIT` that each
  `posting_id` uses exactly one currency and that debit total equals credit total
  (SQLSTATE `23514` otherwise), plus the partial index `money_ledger_entries_order_idx`
  on `order_id WHERE order_id IS NOT NULL`. Step 5's posting service appends balanced
  postings; a positive cash commission is DEBIT `provider_receivable` / CREDIT
  `platform_revenue`. The zero-sum property test proves the pure Java rule.
- `money_earnings` – provider earnings rows (`PENDING`, `AVAILABLE`, `PAID_OUT`) with
  availability time. Unused for cash orders in Step 5: the provider already holds the
  cash minus commission, so nothing is owed to the provider by the platform.

### 2.8 Resolution (`V008`)

- `resolution_disputes` – one active dispute per order (partial unique index on
  `order_id WHERE status IN ('OPEN', 'AWAITING_RESPONSE', 'UNDER_REVIEW')`), reason,
  description, status (`OPEN`, `AWAITING_RESPONSE`, `UNDER_REVIEW`, `RESOLVED`,
  `REJECTED`, `WITHDRAWN`), `opened_at`, `response_deadline` (must be after `opened_at`),
  response/resolution timestamps, optimistic `version`.
- `resolution_dispute_events` – append-only timeline of a dispute (actor, type, note).
- `resolution_compensations` – compensation decision linked to a dispute and order:
  amount, currency, status (`PROPOSED`, `APPROVED`, `PAID`, `REJECTED`), approver,
  ledger posting id.
- `resolution_reviews` – one review per order and author: rating 1–5, comment, one
  provider reply (`reply_text` and `replied_at` must be set together), status
  (`PUBLISHED`, `HIDDEN`).

### 2.9 Notification and audit (`V009`)

- `notification_messages` – outbound or in-app notification per user: channel (`IN_APP`,
  `EMAIL`, `SMS`, `PUSH`), template key, payload, status (`PENDING`, `SENT`, `FAILED`,
  `READ`), optional outbox link.
- `notification_chat_threads` / `notification_chat_messages` – one chat thread per order
  and its messages (sender, body, time).
- `audit_events` – append-only audit trail: time, optional actor/role, module, event type,
  aggregate type/id, optional order and correlation ids, JSONB payload. Indexed by
  aggregate, by order and by time. `UPDATE` and `DELETE` are rejected by trigger.

---

## 3. Database-enforced rules at a glance

| Rule | Mechanism | Where |
|---|---|---|
| State and enum vocabularies | `CHECK (col IN (...))` | every stateful table |
| `COMPLETED` order must be paid | `CHECK` | `fulfilment_orders` |
| Payment only in late order states | `CHECK` | `fulfilment_orders` |
| Processing step only after processing started | `CHECK` | `fulfilment_orders` |
| Provider listable only when verified | `CHECK` | `provider_profiles` |
| Positive money amounts, 3-letter uppercase currency | `CHECK` | money, booking, custody tables |
| Slots / schedules / working hours ordered | `CHECK` | requests, legs, working hours |
| Review reply text and timestamp paired | `CHECK` | `resolution_reviews` |
| At most one `SENT` quotation per request | partial unique index | `booking_quotations_one_sent_per_request` |
| At most one active inventory revision per custody record | partial unique index | `custody_revisions_one_active_per_record` |
| One confirmation per party per revision | unique constraint | `custody_confirmations_party_unique` |
| One default address per user | partial unique index | `identity_addresses_one_default_per_user` |
| One active dispute per order | partial unique index | `resolution_disputes_one_active_per_order` |
| One pending outbox scan target | partial index | `shared_outbox_messages_pending_idx` |
| One payment per order | unique constraint | `money_payments_order_id_key` |
| One commission snapshot per order | unique constraint | `money_order_commission_snapshots_order_id_key` |
| Locked revision immutable; children immutable | `BEFORE ... FOR EACH ROW` triggers | `custody_revisions_guard`, `custody_revision_items_guard`, `custody_confirmations_child_guard` |
| Revision cannot be created `LOCKED` or locked without two distinct confirmations | trigger | `custody_guard_revision_write()` |
| Every ledger posting uses one currency and sums to zero | deferred constraint trigger checked at `COMMIT` | `money_ledger_entries_balanced` calling `money_ledger_assert_posting_balanced()` (`V010`) |
| Confirmations, evidence, commission snapshots, ledger lines, dispute events, audit events are append-only | `BEFORE UPDATE OR DELETE` trigger | `shared_reject_append_only_mutation()` |
| Optimistic concurrency | `version` column, `UPDATE ... WHERE id = ? AND version = ?` | repositories |
| Lost-row safety during concurrent updates | `SELECT ... FOR UPDATE` inside `@Transactional` services | application services |

SQLSTATE codes used by the guards: `23514` (`check_violation`, also raised explicitly by
the trigger functions), `23505` (`unique_violation`), `23503` (`foreign_key_violation`).
Spring's JDBC exception translator turns these into `DataIntegrityViolationException`.
The ledger balance trigger is deferred because the lines of one posting are inserted one
statement at a time and only form a complete posting by the time the transaction commits;
an ordinary row trigger would reject the first line before its counterpart exists.

---

## 4. Default policy values (seeded in `V001` and `V007`)

| Key / table | Version 1 value | Meaning |
|---|---|---|
| `shared_policy_versions.quotation_validity_hours` | `{"hours": 24}` | A quotation is valid 24 h; asking a question does not pause it |
| `shared_policy_versions.delivery_confirmation_hours` | `{"hours": 48}` | Customer has 48 h to confirm delivery before admin review |
| `shared_policy_versions.delivery_reminder_hours` | `{"hours": [12, 24]}` | Reminders 12 h and 24 h after handover |
| `shared_policy_versions.dispute_window_hours` | `{"hours": 48}` | Dispute window after delivery |
| `shared_policy_versions.weight_tolerance` | `{"percent": 5, "kg": 0.5}` | Lower verified weight tolerance: 5 % or 0.5 kg, whichever is larger |
| `shared_policy_versions.piece_threshold` | `{"pieces": 15}` | Piece count threshold used by intake checks |
| `money_commission_policies` | `version = 1, rate = 0.1000` | 10 % platform commission |
| `money_ledger_accounts` | `provider_receivable`, `platform_revenue` | Cash-first ledger accounts |
| `provider_garment_categories` | 7 rows | Shirt, trousers, dress, jacket, coat, bedding, other (FR/AR) |
| `provider_service_types` | 4 rows | Wash & fold, wash & iron, dry clean, ironing only (FR/AR) |

Changing a policy means inserting a new version row and selecting the highest
`effective_from` (or a new explicit version), never editing an old row. Since Step 5,
every order stores the commission rate and policy version current at creation and gets an
immutable `money_order_commission_snapshots` row in the same transaction; a later policy
version applies only to orders created after it.

---

## 5. Deliberately not done yet

- **Application-role privileges and row-level security.** Locally the single `laundry`
  role is a superuser; triggers enforce immutability even for the owner. Separating a
  migration role from a restricted application role and enabling RLS (ADR 010) is a
  later hardening step.
- **Online payments, refunds, provider earnings and payouts.** Step 5's cash flow books
  only the provider's commission debt (`provider_receivable` → `platform_revenue`).
  `money_refunds` and `money_earnings` remain unused, and the plan's `holdPayout()`
  contract is deferred until online payments put the platform in the cash path.
- **Reconciliation job and account-balance reporting.** `MoneyApi.reconciliationMismatches()`
  is a read-only canary; a scheduled job with alerting and views for balances/statements
  arrive with operations work.
- **Admin workflow for commission policies and HTTP endpoints.** Step 5 reads the current
  policy and tests insert new versions directly; publishing a policy and exposing money
  use cases over HTTP are later slices.
- **Outbox worker / event publication registry.** Tables and indexes exist; the worker,
  notification sending and Spring Modulith event publication integration arrive with
  identity/audit in Step 6. Step 5's `OrderCreated` listener is deliberately synchronous
  and shares the order-creation transaction.
- **Retention/partitioning** of audit and evidence metadata: planned for the retention
  rules in the plan's storage section.
- **Cross-module data access.** Each module gets its own repositories when its use cases
  need them; Steps 4–5 cover the aggregates backed by pure state machines plus the
  order-to-cash money path.
- **Transaction isolation tuning.** The default `READ COMMITTED` plus explicit
  `SELECT ... FOR UPDATE` row locks is sufficient for the guards required now; deadlock
  retries will be added when multi-row workflows appear.

---

## 6. Inspecting the schema locally

With the local stack running (`docker compose -f infra/compose.yaml up -d`):

```powershell
# tables in the local database
docker exec laundry-platform-postgres-1 psql -U laundry -d laundry -c "\dt"

# applied migrations and checksums
docker exec laundry-platform-postgres-1 psql -U laundry -d laundry `
  -c "SELECT version, description, success, checksum FROM flyway_schema_history ORDER BY installed_rank"

# PostGIS version
docker exec laundry-platform-postgres-1 psql -U laundry -d laundry `
  -c "SELECT postgis_lib_version()"

# triggers protecting custody, append-only history, ledger balance and audit rows
docker exec laundry-platform-postgres-1 psql -U laundry -d laundry `
  -c "SELECT tgname FROM pg_trigger WHERE NOT tgisinternal ORDER BY tgname"
```

To start from an empty local database, remove the volume
(`docker compose -f infra/compose.yaml down -v`) and start the stack again. The
application (or `mvnw test`) applies all migrations automatically.

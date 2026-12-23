# ADR 015 - Canonical state catalogue and pure state machines

- **Status:** Accepted
- **Date:** 2026-12-23
- **Plan reference:** Phase 0 item 4 (state catalogue); Phase 1 item 2 (order, quotation,
  leg and revision state machines as pure code); Phase 1 exit criteria (property tests run
  10,000 random command sequences with no illegal state); section 4 canonical order
  diagram and state vocabularies.

## Context

The plan's audit found that the earlier documents and diagrams disagreed on state
machines: request, quotation and order states were mixed; delivery timeout auto-confirmed
in a diagram; a hold could jump an order back into processing and skip inventory
confirmation; cash orders credited provider earnings even though the provider held the
cash; and cancelling after collection had no path to give the goods back.

The audited plan answers the important cases in its canonical section 4 order diagram and
state vocabularies, but it does not draw every edge for the request, transport leg or
inventory revision. Phase 1 item 2 needs executable rules now, before the database schema
and services are built, so that persistence and tests derive from one catalogue instead of
inventing their own enums.

## Decision

1. **One catalogue.** `docs/state-catalogue.md` is the canonical vocabulary and transition
   tables. Its code counterpart lives in each owning module under `internal/domain`:
   - `booking`: `RequestStateMachine`, `QuotationStateMachine`
   - `fulfilment`: `OrderStateMachine`/`LaundryOrder`, `TransportLegStateMachine`
   - `custody`: `RevisionStateMachine`
   All machines are pure deterministic functions: no Spring, database, clock or random
   source. Each command either returns the next value or throws
   `com.laundry.shared.IllegalTransitionException`; unknown or illegal commands are always
   rejected and change nothing. The exception lives in `shared` because it is a shared
   contract error, not a business rule.

2. **Order keeps four concerns separate.** `LaundryOrder` is an immutable record holding
   `state`, `hold`, `paymentStatus` and `processingStep`:
   - `hold` is `NONE`, `DISPUTE` or `ADMIN`; any non-`NONE` hold rejects every command
     before the state table is consulted. `placeHold(...)` and `liftHold()` never change
     the state, payment status or step, so the order resumes exactly where it stopped. At
     most one hold is active. A hold may be placed on a terminal order (for the 48-hour
     post-delivery dispute window) without making it non-terminal.
   - `paymentStatus` is `UNPAID` or `PAID`. `RECORD_CASH_PAYMENT` is allowed only in
     `READY_FOR_RETURN`, `DELIVERED_PENDING` or `DELIVERY_UNCONFIRMED` while unpaid. It
     changes payment only, never state or step. `CONFIRM_DELIVERY` requires `PAID`, so the
     diagram's "confirmed and paid" edge is a transition with a guard, and `COMPLETED`
     always implies paid. Cash disagreement leaves the order unpaid and opens a dispute
     through a hold (wiring comes with the money/resolution steps).
   - `processingStep` increments by one only through `ADVANCE_PROCESSING_STEP` in
     `IN_PROCESSING`; state changes leave it untouched.
   - `EXPIRE_DELIVERY_CONFIRMATION` moves `DELIVERED_PENDING` to
     `DELIVERY_UNCONFIRMED`. It is not a terminal state and has no automatic exit; only
     explicit `CONFIRM_DELIVERY` (customer or admin, paid) completes the order.
   - `CANCEL` before collection goes directly to `CANCELLED`; after collection it goes
     to `RETURNING` and requires `HAND_BACK_ITEMS` before `CANCELLED`. Refusing a price
     change also goes to `RETURNING`. Cancellation is rejected once processing has begun.
   - `SUBMIT_INVENTORY_REVISION` is the "revision submitted" edge from
     `AWAITING_INTAKE` and the "new revision" self-loop in `AWAITING_CONFIRMATION`.

3. **Interpretations adopted for tables the plan only lists.** Future changes to these
   tables need a new ADR, as the plan requires for core state machines.
   - **Request** (`SUBMITTED`, `ACCEPTED`, `DECLINED`, `CANCELLED`, `EXPIRED`,
     `CONVERTED`): provider accepts or declines only from `SUBMITTED`; an open request
     (`SUBMITTED` or `ACCEPTED`) may be cancelled or expire; only `ACCEPTED` can `CONVERT`
     when its quotation is accepted. All four end states are terminal.
   - **Quotation**: `REQUEST_CHANGE` moves `SENT` to `CHANGE_REQUESTED`; `EXPIRE` stays
     allowed from both active states because asking does not pause the expiry clock. A
     new version supersedes from `SENT` or `CHANGE_REQUESTED`, and an `EXPIRED` quotation
     has the single exit `SUPERSEDE` (reissue while the request is open). `ACCEPTED`,
     `REJECTED` and `SUPERSEDED` are terminal. A second `REQUEST_CHANGE` on the same
     version is rejected; one `SENT` quotation per request remains a future partial unique
     index, checked by the application/database.
   - **Transport leg**: `PLANNED -> SCHEDULED -> EN_ROUTE -> ARRIVED -> DONE`; `FAIL` is
     allowed from `SCHEDULED`, `EN_ROUTE` and `ARRIVED`; `CANCEL` only from `PLANNED` or
     `SCHEDULED`. `DONE`, `FAILED` and `CANCELLED` are terminal. A leg never moves the
     order by itself.
   - **Inventory revision**: states `OPEN`, `CONFIRMED_BY_CUSTOMER`,
     `CONFIRMED_BY_PROVIDER`, `LOCKED`, `SUPERSEDED`. Either party may confirm first from
     `OPEN`; only the other party's confirmation reaches `LOCKED`, so the same party
     cannot confirm twice. `SUPERSEDE` is allowed from `OPEN` and both half-confirmed
     states, not from `LOCKED`. `LOCKED` and `SUPERSEDED` are terminal. A correction is a
     new `OPEN` revision instance; immutability of a locked revision in the database
     (row lock, triggers) and confirmation rows are Step 4 persistence concerns.

4. **Property-based tests are part of the build.** jqwik 1.10.2 runs in test scope next to
   JUnit 5. Each machine has JUnit example tests for named rules and a jqwik property that
   folds random command sequences of up to 40 commands, with 10,000 tries for each machine,
   checking invariants after every step. The order machine also has a 2,000-try hold
   property. jqwik's run database is written under the Maven build directory, not the
   source tree.

## Consequences

- Later Flyway migrations, entities and application services use these state names and
  call these pure rules; they do not re-encode transitions in SQL or controllers.
- Illegal client commands fail as `IllegalTransitionException` before persistence; the web
  layer can map it to HTTP 409 with a stable problem code in a later step.
- A timed-out delivery now needs an explicit admin/customer confirmation, so no order can
  complete unpaid or without a delivery confirmation. This is an intentional deviation
  from the older auto-confirming diagram and matches the plan's audit fix.
- Holds remain observable flags; a dispute or suspension can be lifted without guessing
  which step to resume.
- The pure model does not enforce authorization, ownership, idempotency keys, optimistic
  locking (`If-Match`), timers, amounts or commission; those are added in Steps 4-6 without
  adding states here.
- Scope of this ADR is limited to the request, quotation, order, transport leg and
  inventory revision machines. A future change to any table above requires a new ADR.

## Rejected options

- **Holds as states (`DISPUTED`, `SUSPENDED`).** Rejected because lifting a hold then has
  to guess the interrupted step; the plan explicitly requires a flag that resumes in
  place.
- **Auto-confirm on delivery timeout.** Rejected because it would complete an order
  without confirmation (and potentially without payment); the plan requires an admin
  review state.
- **Keeping payment status or processing step inside the state enum.** Rejected because
  it multiplies states and lets unrelated changes overwrite each other; the plan requires
  separate fields.
- **Spring Statemachine or database-driven transition tables now.** Rejected for this
  step: plain enums and immutable maps are easier to read, need no runtime framework and
  give the property tests a pure function. A framework can be reconsidered when
  persistence and workflow needs are clearer.
- **Encoding transitions only as PostgreSQL constraints/triggers.** Rejected as the
  primary source: the rules would be untestable without a database and duplicated in
  services; constraints will later reinforce the pure rules.

# Canonical state catalogue

- **Status:** adopted for Phase 1 (23 December 2026)
- **Sources:** *Laundry Marketplace: Architecture and Delivery Plan*, section 4 (canonical order
  state diagram, state vocabularies, decision table) and section 3 (documentation audit fixes)
- **Executable form:** the transition tables in `backend/src/main/java/com/laundry/.../internal/domain/`
- **Decisions about un-drawn tables:** [ADR 015](adr/015-state-catalogue-and-pure-state-machines.md)
- **Learning guide:** [03-state-machines.md](learning/03-state-machines.md)
- **Latest extension decisions:** [ADR 019](adr/019-provider-posts-requests-and-pickup.md)

This is the one vocabulary the schema, API, diagrams and tests derive from. A state name means
the same thing everywhere it appears. Holds, payment status and processing progress are **not**
order states.

---

## 0. How to read the machines

Every machine in this catalogue is a **pure finite state machine**:

```
(state, command) -> next state            if the command is allowed
(state, command) -> IllegalTransitionException   otherwise
```

- **State** - one value of an enum, written in `CAPITALS`.
- **Command** - an intent to change something, written in `CAPITALS` (for example
  `COLLECT`, `ACCEPT`, `CONFIRM_PROVIDER`).
- **Transition** - the one state reached when a command is allowed. A machine is
  deterministic: the same state and command always give the same result.
- **Guard** - an extra condition checked before a transition (payment recorded, hold absent).
- **Terminal** - no outgoing transition; every command is rejected.
- **Rejected** - the machine throws
  [`IllegalTransitionException`](../backend/src/main/java/com/laundry/shared/IllegalTransitionException.java)
  and changes nothing. In a later step the web layer maps this to HTTP `409 Conflict`.

Rules not listed on a table (for example "one `SENT` quotation per request") are
**application or database constraints**, not state-machine edges, because they need a
transaction, a clock or a lock to check.

---

## 1. Order (`fulfilment`)

Source: the canonical order diagram in the plan (section 4, page 7) plus the delivery-timeout,
hold and cash fixes in the plan's audit table. Code:
[`OrderState`](../backend/src/main/java/com/laundry/fulfilment/internal/domain/OrderState.java),
[`OrderCommand`](../backend/src/main/java/com/laundry/fulfilment/internal/domain/OrderCommand.java),
[`OrderStateMachine`](../backend/src/main/java/com/laundry/fulfilment/internal/domain/OrderStateMachine.java),
[`LaundryOrder`](../backend/src/main/java/com/laundry/fulfilment/internal/domain/LaundryOrder.java).

### 1.1 Separate fields

An order stores four things separately:

| Field | Values | Meaning |
|---|---|---|
| `state` | the 12 states below | Where the order is in the canonical diagram |
| `hold` | `NONE`, `DISPUTE`, `ADMIN` | A flag that freezes progress; never a state |
| `paymentStatus` | `UNPAID`, `PAID` | Whether cash was recorded at handover |
| `processingStep` | integer, starts at `0` | How many processing steps are completed |

Initial order: `(AWAITING_COLLECTION, NONE, UNPAID, 0)`.

### 1.2 Transitions

| State | Command | Next state | Diagram label / rule |
|---|---|---|---|
| `AWAITING_COLLECTION` | `COLLECT` | `AWAITING_INTAKE` | collected, custody opens |
| `AWAITING_COLLECTION` | `CANCEL` | `CANCELLED` | cancelled before collection |
| `AWAITING_INTAKE` | `SUBMIT_INVENTORY_REVISION` | `AWAITING_CONFIRMATION` | revision submitted |
| `AWAITING_INTAKE` | `CANCEL` | `RETURNING` | cancelled after collection |
| `AWAITING_CONFIRMATION` | `SUBMIT_INVENTORY_REVISION` | `AWAITING_CONFIRMATION` | new revision (self-loop) |
| `AWAITING_CONFIRMATION` | `LOCK_INVENTORY_SAME_PRICE` | `AWAITING_PROCESSING` | locked, same price |
| `AWAITING_CONFIRMATION` | `LOCK_INVENTORY_PRICE_CHANGED` | `AWAITING_PRICE_APPROVAL` | locked, price differs |
| `AWAITING_CONFIRMATION` | `CANCEL` | `RETURNING` | cancelled after collection |
| `AWAITING_PRICE_APPROVAL` | `APPROVE_PRICE_CHANGE` | `AWAITING_PROCESSING` | approved |
| `AWAITING_PRICE_APPROVAL` | `REFUSE_PRICE_CHANGE` | `RETURNING` | refused |
| `AWAITING_PROCESSING` | `START_PROCESSING` | `IN_PROCESSING` | (no label) |
| `IN_PROCESSING` | `ADVANCE_PROCESSING_STEP` | `IN_PROCESSING` | `processingStep` + 1; state unchanged |
| `IN_PROCESSING` | `PASS_RETURN_INSPECTION` | `READY_FOR_RETURN` | return inspection passed or recorded |
| `READY_FOR_RETURN` | `RECORD_CASH_PAYMENT` | `READY_FOR_RETURN` | `UNPAID` -> `PAID`; state unchanged |
| `READY_FOR_RETURN` | `HAND_OVER` | `DELIVERED_PENDING` | handed over |
| `DELIVERED_PENDING` | `RECORD_CASH_PAYMENT` | `DELIVERED_PENDING` | `UNPAID` -> `PAID`; state unchanged |
| `DELIVERED_PENDING` | `EXPIRE_DELIVERY_CONFIRMATION` | `DELIVERY_UNCONFIRMED` | timer expires; review queue, **no auto-confirm** |
| `DELIVERED_PENDING` | `CONFIRM_DELIVERY` | `COMPLETED` | confirmed and paid; guard: `PAID` |
| `DELIVERY_UNCONFIRMED` | `RECORD_CASH_PAYMENT` | `DELIVERY_UNCONFIRMED` | `UNPAID` -> `PAID`; state unchanged |
| `DELIVERY_UNCONFIRMED` | `CONFIRM_DELIVERY` | `COMPLETED` | customer or admin confirms, paid; guard: `PAID` |
| `RETURNING` | `HAND_BACK_ITEMS` | `CANCELLED` | items handed back |
| `COMPLETED` | - | - | terminal |
| `CANCELLED` | - | - | terminal |

### 1.3 Guards and invariants

- **Hold blocks everything.** While `hold != NONE`, every command is rejected before the
  state table is consulted. `placeHold(DISPUTE | ADMIN)` is allowed only when no hold is
  active; `liftHold()` is allowed only when a hold is active. Neither changes `state`,
  `paymentStatus` or `processingStep`, so lifting a hold resumes at the exact point where
  the order stopped. A hold may also be placed on a terminal order (for example a dispute
  inside the 48-hour window after completion); the order stays terminal.
- **Completed requires payment.** `CONFIRM_DELIVERY` in `DELIVERED_PENDING` or
  `DELIVERY_UNCONFIRMED` is rejected while `paymentStatus == UNPAID`. So
  `state == COMPLETED` always implies `PAID`.
- **Cash is recorded once and only near handover.** `RECORD_CASH_PAYMENT` is allowed only
  in `READY_FOR_RETURN`, `DELIVERED_PENDING` or `DELIVERY_UNCONFIRMED` while `UNPAID`.
  A second `RECORD_CASH_PAYMENT` is rejected.
- **Delivery timeout never auto-confirms.** The timer command only moves
  `DELIVERED_PENDING` to `DELIVERY_UNCONFIRMED`; it cannot run again there, and only an
  explicit `CONFIRM_DELIVERY` reaches `COMPLETED`.
- **Cancellation gives the goods back.** Before collection `CANCEL` closes directly as
  `CANCELLED`; after collection (`AWAITING_INTAKE`, `AWAITING_CONFIRMATION`) and after a
  refused price change, the order goes to `RETURNING` and needs `HAND_BACK_ITEMS` before
  `CANCELLED`. `CANCEL` is not accepted from `AWAITING_PROCESSING`, `IN_PROCESSING`,
  `READY_FOR_RETURN`, `DELIVERED_PENDING`, `DELIVERY_UNCONFIRMED`.
- **Processing steps move separately.** `ADVANCE_PROCESSING_STEP` is allowed only in
  `IN_PROCESSING`; it increments `processingStep` by one and leaves every other field
  untouched. State-changing commands never change `processingStep` or `paymentStatus`.
- **Terminal states absorb commands.** `COMPLETED` and `CANCELLED` reject every
  `OrderCommand`; only the separate hold flag can still be placed or lifted.
- **Derived invariants.** `PAID` appears only in `READY_FOR_RETURN`, `DELIVERED_PENDING`,
  `DELIVERY_UNCONFIRMED` or `COMPLETED`; every earlier state plus `RETURNING` and
  `CANCELLED` is `UNPAID`. `processingStep == 0` in every state before `IN_PROCESSING`
  (including `RETURNING` and `CANCELLED`); a positive step can only appear from
  `IN_PROCESSING` onward.

---

## 2. Request (`booking`)

Source: the plan lists the vocabulary `SUBMITTED, ACCEPTED, DECLINED, CANCELLED, EXPIRED,
CONVERTED` but draws no request diagram; the edges below are adopted in ADR 015. Code:
[`RequestStateMachine`](../backend/src/main/java/com/laundry/booking/internal/domain/RequestStateMachine.java).

Initial state: `SUBMITTED`.

| State | Command | Next state | Meaning |
|---|---|---|---|
| `SUBMITTED` | `ACCEPT_REQUEST` | `ACCEPTED` | provider accepts the request |
| `SUBMITTED` | `DECLINE_REQUEST` | `DECLINED` | provider declines |
| `SUBMITTED` | `CANCEL_REQUEST` | `CANCELLED` | customer cancels before an order exists |
| `SUBMITTED` | `EXPIRE_REQUEST` | `EXPIRED` | request validity elapses |
| `ACCEPTED` | `CONVERT` | `CONVERTED` | accepted quotation creates an order in the same transaction |
| `ACCEPTED` | `CANCEL_REQUEST` | `CANCELLED` | customer cancels before conversion |
| `ACCEPTED` | `EXPIRE_REQUEST` | `EXPIRED` | validity elapses before conversion |
| `DECLINED`, `CANCELLED`, `EXPIRED`, `CONVERTED` | - | - | terminal |

---

## 3. Quotation (`booking`)

Source: plan section 4 state vocabulary and exception rules ("an expired quote can be
reissued as a new version while the request is open; asking a question does not stop the
expiry clock"). Code:
[`QuotationStateMachine`](../backend/src/main/java/com/laundry/booking/internal/domain/QuotationStateMachine.java).

Initial state: `SENT`. One version = one quotation record; a new version is a new record.

| State | Command | Next state | Meaning |
|---|---|---|---|
| `SENT` | `REQUEST_CHANGE` | `CHANGE_REQUESTED` | customer asks for a change or clarification |
| `SENT` | `ACCEPT` | `ACCEPTED` | customer accepts this version |
| `SENT` | `REJECT` | `REJECTED` | customer rejects this version |
| `SENT` | `EXPIRE` | `EXPIRED` | validity elapses |
| `SENT` | `SUPERSEDE` | `SUPERSEDED` | provider issues a newer version |
| `CHANGE_REQUESTED` | `ACCEPT` | `ACCEPTED` | customer accepts after discussion |
| `CHANGE_REQUESTED` | `REJECT` | `REJECTED` | customer rejects, or provider declines to revise |
| `CHANGE_REQUESTED` | `EXPIRE` | `EXPIRED` | validity elapses; asking did not pause the clock |
| `CHANGE_REQUESTED` | `SUPERSEDE` | `SUPERSEDED` | provider issues a newer version |
| `EXPIRED` | `SUPERSEDE` | `SUPERSEDED` | the only exit: reissue as a new version while the request is open |
| `ACCEPTED`, `REJECTED`, `SUPERSEDED` | - | - | terminal |

Not in this machine:

- `EXPIRED` is not terminal because a reissue creates a new version that supersedes it.
- A second `REQUEST_CHANGE` on the same version is rejected; repeated changes are handled by
  `SUPERSEDE` plus the new version's `SENT` state.
- **One `SENT` quotation per request** is a partial unique index in PostgreSQL (later step),
  not a state rule.
- Whether the owning request is still open is checked by the application service.

---

## 4. Transport leg (`fulfilment`)

Source: plan section 4 vocabulary `PLANNED, SCHEDULED, EN_ROUTE, ARRIVED, DONE, FAILED,
CANCELLED`; the plan gives no edges, so the table below is adopted in ADR 015. Code:
[`TransportLegStateMachine`](../backend/src/main/java/com/laundry/fulfilment/internal/domain/TransportLegStateMachine.java).

Initial state: `PLANNED`.

| State | Command | Next state | Meaning |
|---|---|---|---|
| `PLANNED` | `SCHEDULE` | `SCHEDULED` | slot and assignee booked |
| `PLANNED` | `CANCEL` | `CANCELLED` | leg cancelled before scheduling |
| `SCHEDULED` | `START` | `EN_ROUTE` | assignee starts travelling |
| `SCHEDULED` | `FAIL` | `FAILED` | leg fails before departure (for example no-show) |
| `SCHEDULED` | `CANCEL` | `CANCELLED` | leg cancelled before departure |
| `EN_ROUTE` | `ARRIVE` | `ARRIVED` | assignee reaches the point |
| `EN_ROUTE` | `FAIL` | `FAILED` | leg fails on the road |
| `ARRIVED` | `COMPLETE` | `DONE` | leg completed successfully |
| `ARRIVED` | `FAIL` | `FAILED` | leg could not complete |
| `DONE`, `FAILED`, `CANCELLED` | - | - | terminal |

A leg is independent from the order machine: a failed or cancelled leg never changes the
order state by itself. Order transitions stay explicit commands; coordinating a failed leg
with rescheduling or cancellation is application logic for a later step.

---

## 5. Inventory revision and dual confirmation (`custody`)

Source: plan rules "either party can confirm first; the second confirmation locks the
revision in the same transaction" and "corrections create new revisions; locked revisions
are immutable". The plan does not name the revision states; the states below are adopted in
ADR 015. Code:
[`RevisionStateMachine`](../backend/src/main/java/com/laundry/custody/internal/domain/RevisionStateMachine.java).

Initial state: `OPEN` (a freshly submitted revision with no confirmation yet).

| State | Command | Next state | Meaning |
|---|---|---|---|
| `OPEN` | `CONFIRM_CUSTOMER` | `CONFIRMED_BY_CUSTOMER` | customer confirms first |
| `OPEN` | `CONFIRM_PROVIDER` | `CONFIRMED_BY_PROVIDER` | provider confirms first |
| `OPEN` | `SUPERSEDE` | `SUPERSEDED` | a newer revision replaces this one before any confirmation |
| `CONFIRMED_BY_CUSTOMER` | `CONFIRM_PROVIDER` | `LOCKED` | second, distinct confirmation locks the revision |
| `CONFIRMED_BY_CUSTOMER` | `SUPERSEDE` | `SUPERSEDED` | correction replaces it before lock |
| `CONFIRMED_BY_PROVIDER` | `CONFIRM_CUSTOMER` | `LOCKED` | second, distinct confirmation locks the revision |
| `CONFIRMED_BY_PROVIDER` | `SUPERSEDE` | `SUPERSEDED` | correction replaces it before lock |
| `LOCKED`, `SUPERSEDED` | - | - | terminal |

Rules:

- The same party cannot confirm twice; only the other party's confirmation is accepted.
- `LOCKED` is reached **only** from a half-confirmed state by the other party's command.
  It has no outgoing transitions, so a revision can lock at most once and a locked revision
  can never be edited.
- A correction is a **new** revision starting in `OPEN`; the earlier open or
  half-confirmed revision becomes `SUPERSEDED` and its recorded confirmation stays history.
- Row locking (`SELECT ... FOR UPDATE`) and database triggers rejecting updates/deletes on
  locked revisions are persistence concerns for Step 4; the pure machine guarantees the
  ordering rules those mechanisms enforce.

---

## 6. Pickup confirmation (`provider` module, `order_pickups`, V018)

Source: the `order_pickups` status check in `V018__order_pickups.sql` and the service
logic in `PickupService`. Unlike the machines above, pickup transitions are implemented
directly in the service/repository rather than a pure state-machine class.

Initial state: `PROVIDER_SUBMITTED` (provider has submitted count + photo evidence).

| State | Command | Next state | Meaning |
|---|---|---|---|
| `PROVIDER_SUBMITTED` | client confirms | `LOCKED` | client agrees with count/photos; `final_count` = client count or submitted count, `locked_at` set |
| `PROVIDER_SUBMITTED` | client requests adjustment | `ADJUSTMENT_REQUESTED` | client supplies a different count and notes |
| `ADJUSTMENT_REQUESTED` | provider accepts | `LOCKED` | provider agrees with the client count; `locked_at` set |
| `ADJUSTMENT_REQUESTED` | provider rejects | `DISPUTED` | provider disputes the count; waits for admin |
| `DISPUTED` | admin resolves | `LOCKED` | `ADMIN_SUPER_ADMIN` sets `final_count` and `damage_liability` |
| `LOCKED` | - | - | terminal; no further changes are accepted |

Rules and notes:

- `LOCKED` is enforced in the service (only `PROVIDER_SUBMITTED` can be confirmed or
  adjusted; only `ADJUSTMENT_REQUESTED` can be answered; only `DISPUTED` can be
  resolved).
- The schema check also allows `PROVIDER_REVIEWING`, but no current transition uses it.
- Damage tracking fields (`damage_reported`, `damage_photos`, `damage_notes`,
  `damage_liability` ∈ `PROVIDER`, `CLIENT`, `DISPUTED`, `SPLIT`) are stored on the
  pickup record; the provider is expected to be liable for damage they cause, and admin
  resolution records the final liability value.
- A 2-hour auto-lock is intended (`OrderPickupRepository.autoLockTimeout` exists), but
  `PickupService.autoLockTimeouts()` is currently an empty scheduled placeholder.

### Related newer status vocabularies (application-level, V017)

These are simple status columns maintained in `ClientRequestService` — not pure state
machines:

- `client_requests.status`: `OPEN`, `QUOTED` (after a quote is submitted), `ACCEPTED`
  (after the client accepts a quote; other `PENDING` quotes become `WITHDRAWN`),
  `EXPIRED`, `CANCELLED`.
- `client_request_quotes.status`: `PENDING`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`.
  Declining a quote sets the request back to `OPEN` when no `PENDING` quotes remain.
- `provider_posts.pickup` is a boolean flag, not a state.

---

## 7. Planned hand-offs between machines

The original pure machines are wired for the Step 7 catalog/booking slice; the newer
provider-module feature slice (requests/quotes and pickup API) does not yet call these
hand-offs. This table fixes the intended direction so later code does not invent new
states.

| Occurs in | Fact | Effect in another machine |
|---|---|---|
| `booking` quotation | quotation `ACCEPTED` (`QuotationAccepted` event) | request `CONVERT` -> `CONVERTED`; order created at initial state; its two transport legs created at `PLANNED` |
| `custody` revision | revision reaches `LOCKED` (`InventoryLocked` event) | order `LOCK_INVENTORY_SAME_PRICE` -> `AWAITING_PROCESSING`, or `LOCK_INVENTORY_PRICE_CHANGED` -> `AWAITING_PRICE_APPROVAL` |
| `custody` revision | correction submitted before lock | order `SUBMIT_INVENTORY_REVISION` (self-loop in `AWAITING_CONFIRMATION`); old revision `SUPERSEDE`; new revision starts `OPEN` |
| `money` | cash recorded (`recordCash()`) | order `RECORD_CASH_PAYMENT` |
| `custody` / return inspection | return inspection passed or recorded | order `PASS_RETURN_INSPECTION` when in `IN_PROCESSING` |
| delivery | customer or admin confirms | order `CONFIRM_DELIVERY` |
| `resolution` / `fulfilment` | dispute opened or admin suspension | `placeHold(DISPUTE)` or `placeHold(ADMIN)`; lifting calls `liftHold()` |
| delivery timer | 48 h confirmation window elapsed | order `EXPIRE_DELIVERY_CONFIRMATION` -> `DELIVERY_UNCONFIRMED`; never auto-complete |

Timers, amounts and policies are **not** inside the machines: quotation validity 24 h,
confirmation window 48 h, reminders at 12 h and 24 h, admin queue at 48 h, commission 10%,
piece threshold 15, weight tolerance 5% or 0.5 kg, dispute window 48 h. They will be
versioned policy values or scheduling jobs in the application/persistence steps.

---

## 8. Decisions and non-goals

Recorded in [ADR 015](adr/015-state-catalogue-and-pure-state-machines.md):

- The plan's section 4 canonical order diagram wins over older diagrams such as the
  superseded design package (which had different state names and auto-confirmed delivery).
- Holds are flags, not states; payment status and processing step are separate fields.
- Delivery timeout enters an admin review state and never auto-confirms.
- Cancellation after collection passes through `RETURNING`.
- Adopted tables for request, transport leg and revision because the plan lists their
  vocabularies or rules without drawing every edge.
- Pure machines do not enforce authorization, ownership, idempotency, optimistic locking,
  uniqueness, time windows or money arithmetic; those are tested in Steps 4-6.

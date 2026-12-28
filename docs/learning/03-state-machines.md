# Step 3 - Canonical state machines: pure Java rules and property-based tests

> **Plan phase:** Phase 1 - *Core domain* (item 2: order, quotation, transport leg and
> inventory revision state machines as pure code; it also delivers the state catalogue
> listed in Phase 0 item 4).
> **What exists at the end of this step:** one canonical state catalogue, five pure Java
> state machines in the owning modules, JUnit example tests and jqwik property tests that
> fold 10,000 random command sequences through each machine.
> **What does not exist yet (on purpose):** no Spring beans, controllers or database
> tables for these rules, no timeout jobs or clocks, no money/ledger code, no event
> wiring between modules, no authorization or idempotency. Those arrive in Steps 4-6.
> **Decisions recorded:** [ADR 015](../adr/015-state-catalogue-and-pure-state-machines.md)
> (canonical catalogue, hold/payment/step separation, adopted tables, jqwik in the build).
> **Read next to this guide:**
> [`docs/state-catalogue.md`](../state-catalogue.md) and the `internal/domain` packages of
> `booking`, `fulfilment` and `custody`.

---

## 1. Why this step exists

The product promise is **verifiable custody**: who held which items, in what condition,
from collection to return. If an order can drift into a state nobody intended - paid
before handover, processing before the inventory is confirmed, cancelled without getting
the clothes back - the promise is broken even if the screens look fine.

The plan's audit found exactly those risks in the earlier documents:

- a delivery timeout that auto-confirmed receipt;
- a dispute or admin suspension whose "resume" jumped the order into processing and
  skipped inventory confirmation;
- cash orders that credited provider earnings even though the provider already held the
  cash;
- no path to return the goods after cancelling a collected order;
- request, quotation and order states mixed together with different names.

Step 3 turns the audited plan into executable rules **before** any database table or
endpoint exists. The rules are small enough to read and are tested against thousands of
random command sequences, so the schema and services in later steps can be built on a
single vocabulary instead of each inventing its own.

---

## 2. What was built at a glance

| Machine | Owning module | State / command enums | Rules |
|---|---|---|---|
| Laundry order | `fulfilment` | `OrderState` (12), `OrderCommand` (15), plus `Hold` and `PaymentStatus` | [OrderStateMachine](../../backend/src/main/java/com/laundry/fulfilment/internal/domain/OrderStateMachine.java), immutable [LaundryOrder](../../backend/src/main/java/com/laundry/fulfilment/internal/domain/LaundryOrder.java) record |
| Transport leg | `fulfilment` | `TransportLegState` (7), `TransportLegCommand` (6) | [TransportLegStateMachine](../../backend/src/main/java/com/laundry/fulfilment/internal/domain/TransportLegStateMachine.java) |
| Laundry request | `booking` | `RequestState` (6), `RequestCommand` (5) | [RequestStateMachine](../../backend/src/main/java/com/laundry/booking/internal/domain/RequestStateMachine.java) |
| Quotation | `booking` | `QuotationState` (6), `QuotationCommand` (5) | [QuotationStateMachine](../../backend/src/main/java/com/laundry/booking/internal/domain/QuotationStateMachine.java) |
| Inventory revision | `custody` | `RevisionState` (5), `RevisionCommand` (3) | [RevisionStateMachine](../../backend/src/main/java/com/laundry/custody/internal/domain/RevisionStateMachine.java) |

Shared pieces:

- [`shared/IllegalTransitionException.java`](../../backend/src/main/java/com/laundry/shared/IllegalTransitionException.java)
  is the one domain error raised when a command is rejected.
- [`docs/state-catalogue.md`](../state-catalogue.md) is the human-readable catalogue; its
  tables mirror the code and record which edges were adopted where the plan only gave a
  vocabulary.
- Tests live next to the module package names:
  `src/test/java/com/laundry/{booking,custody,fulfilment}/`.
- `backend/pom.xml` adds **jqwik 1.10.2** in `test` scope and stores its small failure
  database under the Maven build directory.

Nothing in this step depends on Spring, a database, a clock or a random source. You can
run every machine with `jshell`, a unit test or a benchmark without booting the app.

---

## 3. State machines in plain terms

A **state machine** is a list of possible situations (**states**) and the allowed moves
(**transitions**) between them. For example, an order is either awaiting collection,
being inspected, in processing, or completed; it cannot jump from awaiting collection
straight to completed.

The vocabulary of a finite state machine is short:

| Term | Meaning here |
|---|---|
| **State** | A value of an enum such as `OrderState.AWAITING_COLLECTION`: everything we need to know about where the order is. |
| **Command** | An intent to change the state, such as `COLLECT` or `CONFIRM_DELIVERY`. Written in the imperative. |
| **Transition** | The one next state for `(state, command)`. |
| **Guard** | An extra condition that must hold before a transition, such as "payment is `PAID`". |
| **Terminal state** | A state with no outgoing transition: `COMPLETED`, `CANCELLED`, `ACCEPTED`, ... |
| **Invariant** | A property that must be true in every reachable state, e.g. "a completed order is paid". |
| **Pure function** | A function whose result depends only on its arguments and that changes nothing outside itself. |

The plan's audit used **command** vocabulary rather than event vocabulary on purpose:
the same intent travels from the web layer (`POST /orders/{id}/commands/start-processing`)
through the application service to this function. "Event" words like `QuotationAccepted`
describe a **past fact** published after the change; they are not commands.

Each machine is a **deterministic function**:

```
transition(state, command) = next state          if the command is allowed
transition(state, command) = throws IllegalTransitionException   otherwise
```

"Otherwise" includes both an unknown edge in the table and a failed guard (a hold is
active, payment is missing, a duplicate confirmation). The caller cannot accidentally get
a partially changed order: the record is immutable, so a rejected command leaves the
caller's object untouched.

### 3.1 The transition table in Java

All the small machines use the same shape. Here is the order machine's table:

```java
private static final Map<OrderState, Map<OrderCommand, OrderState>> TRANSITIONS =
    buildTransitions();
```

and, inside `buildTransitions()`:

```java
EnumMap<OrderState, Map<OrderCommand, OrderState>> transitions =
    new EnumMap<>(OrderState.class);
transitions.put(
    OrderState.AWAITING_COLLECTION,
    Map.of(
        OrderCommand.COLLECT, OrderState.AWAITING_INTAKE,
        OrderCommand.CANCEL, OrderState.CANCELLED));
// ... all other states ...
return Collections.unmodifiableMap(transitions);
```

Why this shape rather than a `switch` with 12 states × 15 commands?

- **`EnumMap`** is a map specialised for enum keys: small, fast and type-safe.
- **`Map.of(...)`** creates an immutable map in one line; an attempt to mutate it throws.
- **`Collections.unmodifiableMap`** wraps the outer map so nothing can add a state later.
- **Lookup is uniform:** `TRANSITIONS.get(from).get(command)` returns `null` when the
  command is not allowed, and that one check drives the rejection.
- **`allowedCommands(from)`** returns the table's key set, so tests and documentation can
  ask "what can happen next?" without duplicating the list.

The pattern repeats in `RequestStateMachine`, `QuotationStateMachine`,
`TransportLegStateMachine`, `RevisionStateMachine` and inside `OrderStateMachine`. It is
a few lines per state, easy to audit against the catalogue.

> **Total function.** In mathematics a function must give one answer for every input. Our
> transition is not total over the enum unless we account for illegal pairs; throwing
> `IllegalTransitionException` is how we keep the model honest. A property test checks that
> *any* state/command pair either has a legal next state or throws exactly that exception -
> never a `NullPointerException`, an `IllegalArgumentException` or a silent no-op.

### 3.2 Why `IllegalTransitionException` lives in `shared`

`com.laundry.shared` is the shared kernel: types every module may use, with no business
rules. An error meaning "this command is not allowed from this state" is a shared
contract detail (later a web layer maps it to HTTP `409 Conflict` with a stable code). It
is not owned by `fulfilment` because `booking` and `custody` raise it too. Putting it in
`shared` introduces no dependency between modules and keeps the boundary test green.

---

## 4. The order machine: four facts, not one giant enum

The canonical order diagram has 12 states and 15 commands. Its most important design
choice, and the one that fixes the audit's critical risks, is what the machine stores:

```java
public record LaundryOrder(
    OrderState state, Hold hold, PaymentStatus paymentStatus, int processingStep) {
  // compact canonical constructor validates impossible combinations
}
```

A **record** is Java's built-in immutable data class: the compiler generates the
constructor, accessors (`state()`, `hold()`, ...), `equals`, `hashCode` and `toString`.
Every "change" returns a new record:

```java
LaundryOrder collected = order.apply(OrderCommand.COLLECT);
```

| Field | Values | Why it is separate |
|---|---|---|
| `state` | 12 canonical values | Where the order is in the diagram |
| `hold` | `NONE`, `DISPUTE`, `ADMIN` | A flag that freezes progress without becoming a state |
| `paymentStatus` | `UNPAID`, `PAID` | Cash can be recorded (or refused) independently of the step |
| `processingStep` | `0`, `1`, `2`, ... | How many processing steps are done; the quote defines how many exist |

If these were folded into one enum you would need states such as
`IN_PROCESSING_STEP_2_PAID` and `DISPUTED_IN_PROCESSING`, every new field would multiply
the others, and lifting a hold would require remembering which state to return to. Four
fields keep each rule independent.

The canonical constructor rejects combinations the machine can never produce:

```java
if (processingStep < 0) {
  throw new IllegalArgumentException("processingStep must be >= 0");
}
if (state == OrderState.COMPLETED && paymentStatus != PaymentStatus.PAID) {
  throw new IllegalArgumentException("A completed order must be paid");
}
```

This is a second line of defence behind the transition guards. A programming mistake that
tried to build a completed unpaid order fails immediately instead of reaching a test or
the database.

### 4.1 Holds: a flag that freezes without moving

The plan says: *"A hold blocks commands and never changes state."* The order machine
checks the hold **before** consulting the transition table and handles hold operations as
separate methods on the record:

```java
if (order.hold() != Hold.NONE) {
  throw new IllegalTransitionException(
      "Order is on hold (" + order.hold() + "): " + command + " is blocked");
}
```

```java
public LaundryOrder placeHold(Hold newHold) {
  if (newHold == Hold.NONE) {
    throw new IllegalArgumentException("Use liftHold() to clear an active hold");
  }
  if (hold != Hold.NONE) {
    throw new IllegalTransitionException("Order already has an active hold: " + hold);
  }
  return new LaundryOrder(state, newHold, paymentStatus, processingStep);
}

public LaundryOrder liftHold() {
  if (hold == Hold.NONE) {
    throw new IllegalTransitionException("Order has no active hold to lift");
  }
  return new LaundryOrder(state, Hold.NONE, paymentStatus, processingStep);
}
```

Consequences you can rely on:

- A dispute (`DISPUTE`) or an admin suspension (`ADMIN`) placed while the order is in
  `IN_PROCESSING` with `processingStep == 1` leaves every other field untouched.
- Every progress command - including `ADVANCE_PROCESSING_STEP`, `RECORD_CASH_PAYMENT`,
  `CONFIRM_DELIVERY` and state changes - is rejected while the hold is active.
- Lifting the hold returns a record equal to the one that existed before the hold, so the
  order continues at step 2 instead of jumping to processing or skipping confirmation.
- Only one hold can be active; placing a second one is rejected rather than silently
  replacing the first.
- A hold may still be placed on a terminal order. That matters for a dispute opened
  inside the 48-hour post-delivery window: the order stays `COMPLETED` (its state does not
  change) but the hold flag is visible for finance or resolution. Terminal states still
  reject all progress commands.
- The frozen behaviour is pure and local: no scheduler or database row is needed to
  "pause" anything.

### 4.2 Payment and completion: the guard behind "confirmed and paid"

The diagram labels the final edge of the delivery path "confirmed and paid". If we
modeled that as one atomic command, an unpaid order could become completed just because
someone clicked confirm. Instead:

1. `RECORD_CASH_PAYMENT` is a command that changes **only** `paymentStatus`, and only
   when the order is in `READY_FOR_RETURN`, `DELIVERED_PENDING` or
   `DELIVERY_UNCONFIRMED` and still `UNPAID`.
2. `CONFIRM_DELIVERY` changes state to `COMPLETED`, but only if `paymentStatus == PAID`.

```java
private static LaundryOrder recordCashPayment(LaundryOrder order) {
  if (order.paymentStatus() == PaymentStatus.PAID) {
    throw new IllegalTransitionException("Order: cash payment is already recorded");
  }
  if (!PAYMENT_RECORDABLE_STATES.contains(order.state())) {
    throw new IllegalTransitionException(
        "Order: RECORD_CASH_PAYMENT is not allowed in state " + order.state());
  }
  return new LaundryOrder(order.state(), order.hold(), PaymentStatus.PAID, order.processingStep());
}
```

```java
if (next == OrderState.COMPLETED && order.paymentStatus() != PaymentStatus.PAID) {
  throw new IllegalTransitionException(
      "Order: CONFIRM_DELIVERY requires payment to be recorded first");
}
```

Why is payment allowed from `READY_FOR_RETURN` as well as after `HAND_OVER`? At launch
cash is paid at handover, and a provider may record it just before or just after tapping
"handed over". Both orderings produce the same result:

```
READY_FOR_RETURN --RECORD_CASH_PAYMENT--> READY_FOR_RETURN --HAND_OVER--> DELIVERED_PENDING
READY_FOR_RETURN --HAND_OVER--> DELIVERED_PENDING --RECORD_CASH_PAYMENT--> DELIVERED_PENDING
```

The unit test `cashCanBeRecordedWhenItemsAreReadyOrAfterHandover` asserts both paths give
equal records. Payment cannot be recorded twice and cannot be recorded in early states,
so a cancelled or still-processing order is never marked paid. If the customer refuses
to pay cash at handover, the order remains `UNPAID` and the future resolution module opens
a dispute, which calls `placeHold(Hold.DISPUTE)`; nothing is completed while unpaid.

### 4.3 Processing step advances on its own

`ADVANCE_PROCESSING_STEP` is allowed only in `IN_PROCESSING`:

```java
if (order.state() != OrderState.IN_PROCESSING) {
  throw new IllegalTransitionException(
      "Order: ADVANCE_PROCESSING_STEP is not allowed in state " + order.state());
}
return new LaundryOrder(
    order.state(),
    order.hold(),
    order.paymentStatus(),
    Math.addExact(order.processingStep(), 1));
```

`Math.addExact` fails loudly on integer overflow instead of wrapping to a negative step.
State changes never touch `processingStep`, and step changes never touch the state or
payment. `PASS_RETURN_INSPECTION` keeps the completed count when the order becomes
`READY_FOR_RETURN`. How many steps a quote defines is not a field of this pure machine
yet; that policy snapshot arrives with quotations/money and can be checked by the
application service before allowing return inspection.

### 4.4 Cancellation and the delivery timeout

Two audit fixes are visible directly in the order table:

- **Cancellation after collection must return the goods.**
  `AWAITING_COLLECTION --CANCEL--> CANCELLED`, but
  `AWAITING_INTAKE` / `AWAITING_CONFIRMATION` / `AWAITING_PRICE_APPROVAL` (refused)
  go to `RETURNING`, and only `HAND_BACK_ITEMS` reaches `CANCELLED`. The state
  `RETURNING` is not terminal, so the order cannot be archived while the provider still
  holds the clothes. `CANCEL` is rejected once processing starts.
- **Delivery timeout never auto-completes.**
  `DELIVERED_PENDING --EXPIRE_DELIVERY_CONFIRMATION--> DELIVERY_UNCONFIRMED`. That state
  is where the admin review queue looks. There is no timer that moves it to `COMPLETED`;
  only an explicit `CONFIRM_DELIVERY` (customer or admin) does, and only when paid.

### 4.5 A short walk through the happy path

With same-price processing:

```
AWAITING_COLLECTION
  --COLLECT--> AWAITING_INTAKE
  --SUBMIT_INVENTORY_REVISION--> AWAITING_CONFIRMATION
  --LOCK_INVENTORY_SAME_PRICE--> AWAITING_PROCESSING
  --START_PROCESSING--> IN_PROCESSING
  --ADVANCE_PROCESSING_STEP--> IN_PROCESSING (processingStep = 1)
  --PASS_RETURN_INSPECTION--> READY_FOR_RETURN
  --HAND_OVER--> DELIVERED_PENDING
  --RECORD_CASH_PAYMENT--> DELIVERED_PENDING (PAID)
  --CONFIRM_DELIVERY--> COMPLETED
```

With a price difference:
`AWAITING_CONFIRMATION --LOCK_INVENTORY_PRICE_CHANGED--> AWAITING_PRICE_APPROVAL`, then
`APPROVE_PRICE_CHANGE` reaches `AWAITING_PROCESSING`, while `REFUSE_PRICE_CHANGE` goes to
`RETURNING` and needs `HAND_BACK_ITEMS` before `CANCELLED`. A correction before lock is
`AWAITING_CONFIRMATION --SUBMIT_INVENTORY_REVISION--> AWAITING_CONFIRMATION` (the "new
revision" self-loop).

---

## 5. Request and quotation machines (`booking`)

The booking module has two small table-only machines in the same style. The state tables
are in [the catalogue](../state-catalogue.md#2-request-booking); the ideas to notice are:

- **A request exists before an order.** Its states are `SUBMITTED`, `ACCEPTED`,
  `DECLINED`, `CANCELLED`, `EXPIRED`, `CONVERTED`. A provider accepts or declines a
  submitted request; an open request may be cancelled or expire; only `ACCEPTED` can
  `CONVERT` when a quotation is accepted. The plan vocabulary lists these states but
  does not draw the request diagram, so the edges are recorded as an adopted interpretation
  in ADR 015.
- **Quotation expiry keeps running during a change request.** `SENT --REQUEST_CHANGE-->
  CHANGE_REQUESTED`, and `EXPIRE` is a legal command from **both** `SENT` and
  `CHANGE_REQUESTED`. This one line encodes the plan's rule "asking a question does not
  stop the expiry clock".
- **Expired is not terminal.** `EXPIRED` has exactly one outgoing edge:
  `SUPERSEDE`, which replaces it with a new version while the request is open. It cannot
  be accepted, rejected or asked to change.
- **Terminal states absorb.** `ACCEPTED`, `REJECTED` and `SUPERSEDED` have no outgoing
  transitions. An accepted quotation is frozen; a revised quotation is a new record, not
  an edit of the old one.

What is deliberately **not** in this pure machine:

- "At most one `SENT` quotation per request" is a database partial unique index in the
  persistence step, not an edge between states. The same goes for "request is still open".
- 24-hour validity, the clock and the expiry job are application concerns; the machine
  only knows the `EXPIRE` command.
- The future `QuotationAccepted` event will move the request with `CONVERT` and create
  the order plus its transport legs in one transaction. No event wiring exists yet.

---

## 6. Transport leg machine (`fulfilment`)

A transport leg is its own small state machine with the plan vocabulary `PLANNED`,
`SCHEDULED`, `EN_ROUTE`, `ARRIVED`, `DONE`, `FAILED`, `CANCELLED`. The plan gives no
edges, so ADR 015 adopts the natural path plus failure and cancellation branches:

```
PLANNED --SCHEDULE--> SCHEDULED --START--> EN_ROUTE --ARRIVE--> ARRIVED --COMPLETE--> DONE
PLANNED / SCHEDULED --CANCEL--> CANCELLED
SCHEDULED / EN_ROUTE / ARRIVED --FAIL--> FAILED
```

The important separation from the order: **a leg never moves the order by itself**. If a
delivery leg fails, the leg becomes `FAILED` and the order stays exactly where it was
until an application service explicitly transitions the order (for example through a
reschedule or cancellation flow). Keeping the two machines independent avoids hidden
cross-state jumps and makes the order's history auditable.

---

## 7. Inventory revision: dual confirmation and a single lock (`custody`)

The trust core of the product is that the provider's inventory of the customer's clothes
is agreed by both parties and then cannot be changed. The plan states:

- either party can confirm first;
- the second confirmation locks the revision in the same transaction;
- corrections create new revisions, never edits;
- locked revisions are immutable.

The plan does not enumerate revision states, so the pure machine encodes confirmations
and lock status as five states:

| State | Meaning |
|---|---|
| `OPEN` | Submitted, no confirmation yet |
| `CONFIRMED_BY_CUSTOMER` | Customer confirmed first; waiting for provider |
| `CONFIRMED_BY_PROVIDER` | Provider confirmed first; waiting for customer |
| `LOCKED` | Both confirmed; locked and immutable; terminal |
| `SUPERSEDED` | A newer revision replaced this one before lock; terminal |

The table is tiny:

| State | `CONFIRM_CUSTOMER` | `CONFIRM_PROVIDER` | `SUPERSEDE` |
|---|---|---|---|
| `OPEN` | `CONFIRMED_BY_CUSTOMER` | `CONFIRMED_BY_PROVIDER` | `SUPERSEDED` |
| `CONFIRMED_BY_CUSTOMER` | rejected (duplicate) | `LOCKED` | `SUPERSEDED` |
| `CONFIRMED_BY_PROVIDER` | `LOCKED` | rejected (duplicate) | `SUPERSEDED` |
| `LOCKED` | rejected | rejected | rejected |
| `SUPERSEDED` | rejected | rejected | rejected |

Why encode confirmations in states instead of a `Set<Party>` counter inside an aggregate?
Both work; the state form makes every interesting rule visible as an explicit edge:
`CONFIRM_CUSTOMER` from `CONFIRMED_BY_CUSTOMER` is simply absent, so the same party
cannot confirm twice, and `LOCKED` being terminal means the second distinct confirmation
locks exactly once. There is no code to forget checking. The property test additionally
tracks each party's accepted confirmation and proves that `LOCKED` is only entered with
one confirmation from each side and a total lock count of at most one.

A correction is modelled as a **new** revision starting at `OPEN`, while the old one (if
still `OPEN`, `CONFIRMED_BY_CUSTOMER` or `CONFIRMED_BY_PROVIDER`) receives `SUPERSEDE`.
The order machine receives `SUBMIT_INVENTORY_REVISION`, which is its self-loop in
`AWAITING_CONFIRMATION` and restarts confirmation on the order's side. A `LOCKED` revision
cannot be superseded: once it is locked, it stays locked as a historical record.

### 7.1 What the pure machine does not do

Two confirmations may arrive at the same instant from two phones. The pure machine takes
one revision state and one command, so the application transaction (Step 4) must load the
revision with a row lock (`SELECT ... FOR UPDATE`), apply the command, save, and publish
the `InventoryLocked` event in the same transaction. Database triggers will also reject
`UPDATE`/`DELETE` on locked revisions. The state machine's job is to make the rule
unambiguous and proven; the database's job is to make it hold under concurrency.

---

## 8. Where the code lives: modules, packages and tests

The backend is a Spring Modulith modular monolith. Each direct sub-package of
`com.laundry` is a module; its base package is its public contract and everything under
`internal` is hidden from other modules. All Step 3 code stays **inside** the owning
module:

```
backend/src/main/java/com/laundry/
- shared/IllegalTransitionException.java          (shared kernel error, no rules)
- booking/internal/domain/
    RequestState.java, RequestCommand.java, RequestStateMachine.java
    QuotationState.java, QuotationCommand.java, QuotationStateMachine.java
- fulfilment/internal/domain/
    OrderState.java, OrderCommand.java, Hold.java, PaymentStatus.java
    LaundryOrder.java, OrderStateMachine.java
    TransportLegState.java, TransportLegCommand.java, TransportLegStateMachine.java
- custody/internal/domain/
    RevisionState.java, RevisionCommand.java, RevisionStateMachine.java
```

`internal/domain` is the plan's domain ring: pure objects and rules. In later steps the
application ring (`internal/app`) will load aggregates, call these transitions in a
transaction and publish events; the web ring will call the application services. No
module imports another module's `internal` package, and no module gained a new
dependency in this step - `booking` and `fulfilment` already allowed `shared`, and
`custody` already allowed `shared`. `ModularityTest` still passes (3 tests).

The package names of the tests mirror the module names (`com.laundry.booking`,
`com.laundry.fulfilment`, `com.laundry.custody`) so `-Dtest=...` and CI reports are easy
to read. Tests may import the `internal.domain` classes; production modules may not.

---

## 9. Testing: examples, then properties

### 9.1 JUnit 5 example tests

Each machine has a JUnit 5 test class with one small test per named rule or edge. For
example:

```java
@Test
void cancellingAfterCollectionMustHandItemsBackFirst() {
  for (LaundryOrder order : List.of(awaitingIntake(), awaitingConfirmation())) {
    LaundryOrder returning = order.apply(CANCEL);
    assertThat(returning.state()).isEqualTo(OrderState.RETURNING);
    assertThatThrownBy(() -> returning.apply(CONFIRM_DELIVERY))
        .isInstanceOf(IllegalTransitionException.class);

    assertThat(returning.apply(HAND_BACK_ITEMS).state()).isEqualTo(OrderState.CANCELLED);
  }
}
```

Examples are ideal for documenting a specific business rule and for failures that are
easiest to read as a fixed scenario. They cover the happy path, price approval/refusal,
new revisions, both cancellation routes, delivery timeout, unpaid completion, hold
behaviour, processing steps, terminal states, dual confirmation order, duplicate
confirmation and supersede. There are **41 new example tests** (plus the 4 existing
smoke/modularity tests and 6 property tests = 51 tests total).

### 9.2 Why property-based tests?

Example tests only check the cases we thought of. A state machine's risk is the sequence
we did not think of: `CANCEL`, then `HAND_BACK_ITEMS`, then `EXPIRE_DELIVERY_CONFIRMATION`,
then a hold, then ... Could some combination reach a state that breaks an invariant?

**Property-based testing** turns that around. Instead of writing input values by hand,
you state a **property** - something that must hold for *all* inputs - and a framework
generates many inputs to try to falsify it. If a generated input fails, the framework
**shrinks** it (removes commands, simplifies values) so you get the smallest failing
example, plus the random **seed** that reproduces it.

jqwik is the property-based testing engine for JUnit 5. The test is still discovered by
Maven Surefire as a test, but inside it runs a property many times:

```java
class OrderStateMachinePropertyTest {

  @Property(tries = 10_000)
  void randomCommandSequencesNeverLeaveTheLegalStateSpace(
      @ForAll @Size(max = 40) List<OrderCommand> commands) {
    LaundryOrder order = LaundryOrder.initial();
    assertInvariants(order);

    for (OrderCommand command : commands) {
      LaundryOrder before = order;
      order = applyOrReject(before, command);
      assertInvariants(order);
      // ... structural checks that only one field changed ...
    }
  }
}
```

Line by line:

- `@Property(tries = 10_000)` tells jqwik to generate and check 10,000 inputs.
- `@ForAll` marks the generated parameter; `@Size(max = 40)` bounds the generated list
  length. jqwik also mixes in edge cases (empty list, one command, etc.).
- `applyOrReject` calls the machine. If the machine rejects the command with
  `IllegalTransitionException`, the test treats that as a legal rejection and keeps the
  order unchanged - just as the API would return `409` and leave the order as it was.
  Any *other* exception escapes and fails the test.
- `assertInvariants` runs after **every single command**, not only at the end of the
  sequence, so a violation cannot be hidden by later commands.

Here are the invariants checked on every random order:

| Invariant | What a violation would mean |
|---|---|
| `state`, `hold`, `paymentStatus` non-null; `processingStep >= 0` | Corrupt aggregate |
| `COMPLETED` implies `PAID` | An unpaid order completed |
| `PAID` only in `READY_FOR_RETURN`, `DELIVERED_PENDING`, `DELIVERY_UNCONFIRMED`, `COMPLETED` | Cash recorded too early or after cancellation |
| States before handover are `UNPAID`; states before processing have `processingStep == 0` | A field moved at the wrong stage |
| State change changes only `state`; `RECORD_CASH_PAYMENT` changes only payment; `ADVANCE_PROCESSING_STEP` changes only step by +1 | Fields leaking into each other |
| `COMPLETED` is only entered by `CONFIRM_DELIVERY` while already `PAID` | Auto-confirm or unpaid completion |
| A progress command never changes `hold` | Holds leaking into transitions |
| Terminal states reject all commands | A terminal state reopening |

The hold property takes a random prefix, places a real hold, then checks:

```java
@Property(tries = 2_000)
void aHoldBlocksEveryCommandAndNeverChangesTheOrder(
    @ForAll @Size(max = 30) List<OrderCommand> prefix,
    @ForAll("activeHolds") Hold hold) {
  LaundryOrder reached = applyAll(LaundryOrder.initial(), prefix);
  LaundryOrder held = reached.placeHold(hold);

  assertThat(held.state()).isEqualTo(reached.state());
  assertThat(held.paymentStatus()).isEqualTo(reached.paymentStatus());
  assertThat(held.processingStep()).isEqualTo(reached.processingStep());
  for (OrderCommand command : OrderCommand.values()) {
    assertThatThrownBy(() -> held.apply(command))
        .isInstanceOf(IllegalTransitionException.class)
        .hasMessageContaining("hold");
  }
  assertThat(held.liftHold()).isEqualTo(reached);
}
```

`@Provide` supplies only `DISPUTE` and `ADMIN` (not `NONE`) as active holds. The test
proves for 2,000 random histories that placing a hold freezes every command, never
touches the other fields, and that lifting returns exactly the pre-hold record.

### 9.3 The properties and what they prove

| Property test class | Property | Tries | What it proves |
|---|---|---|---|
| `OrderStateMachinePropertyTest` | `randomCommandSequencesNeverLeaveTheLegalStateSpace` | 10,000 | Any command sequence keeps all order invariants; only legal field changes happen; completed only with payment |
| `OrderStateMachinePropertyTest` | `aHoldBlocksEveryCommandAndNeverChangesTheOrder` | 2,000 | A hold blocks every command, changes no other field, can be lifted back to the identical order |
| `TransportLegStateMachinePropertyTest` | `randomCommandSequencesNeverLeaveTheLegalStateSpace` | 10,000 | Only allowed leg edges occur; `DONE`/`FAILED`/`CANCELLED` are absorbing |
| `BookingStateMachinesPropertyTest` | `randomRequestSequencesNeverLeaveTheLegalStateSpace` | 10,000 | Only allowed request edges; terminal request states reject all commands |
| `BookingStateMachinesPropertyTest` | `randomQuotationSequencesNeverLeaveTheLegalStateSpace` | 10,000 | Expiry stays allowed while active; `EXPIRED` only supersedes; accepted/rejected/superseded are absorbing |
| `RevisionStateMachinePropertyTest` | `aRevisionLocksAtMostOnceAndOnlyAfterBothPartiesConfirm` | 10,000 | Confirmation counts per party stay 0/1; `LOCKED` exactly once with both parties; locked/superseded reject all commands |

In total a full test run folds **52,000 generated cases** through the machines (five
10,000-try sequence properties plus the 2,000-try hold property; jqwik also tries mixed-in
edge cases). Pure functions make this cheap: the six property methods run in a few
seconds, while the Spring Boot smoke test alone takes about 13 seconds.

### 9.4 jqwik in the build

`backend/pom.xml` adds:

```xml
<dependency>
    <groupId>net.jqwik</groupId>
    <artifactId>jqwik</artifactId>
    <version>1.10.2</version>
    <scope>test</scope>
</dependency>
```

It is `test` scope, so it never ships in the application jar. Under Spring Boot 4.2.1 the
JUnit Platform resolves to 6.1.3; jqwik 1.10.2 sits on the same platform and its engine
runs alongside Jupiter in Surefire (verified by the build output). Because jqwik writes a
small `.jqwik-database` file to remember failing seeds, the Surefire configuration sets:

```xml
<jqwik.database>${project.build.directory}/.jqwik-database</jqwik.database>
```

so the file lands inside the (ignored) build directory, not in the repository root. The
root `.gitignore` also ignores `.jqwik-database` in case someone runs a test from an IDE
without the Maven property.

jqwik output is useful: every property prints `tries`, `checks`, `seed` and edge-case
counts. If a property ever fails, copy the seed into a rerun or read the shrunk
counterexample from the report to reproduce it deterministically.

---

## 10. Verified results

Run from `backend/`:

```powershell
.\mvnw.cmd spotless:apply
.\mvnw.cmd -B clean verify
.\mvnw.cmd -B test "-Dtest=OrderStateMachinePropertyTest"   # one property test class
```

| Check | Result |
|---|---|
| `.\mvnw.cmd -B clean verify` | `BUILD SUCCESS`; 51 tests, 0 failures, 0 errors, 0 skipped; about 1 min 6 s warm |
| New test classes | 41 JUnit example tests + 6 jqwik properties (`OrderStateMachinePropertyTest` 2, `TransportLegStateMachinePropertyTest` 1, `BookingStateMachinesPropertyTest` 2, `RevisionStateMachinePropertyTest` 1) |
| Property tries | 10,000 per sequence property (5 properties) + 2,000 hold property = 52,000 generated cases |
| Quality gates | Enforcer, Spotless, Error Prone with `-Xlint:all -Werror`, jar packaging all passed |
| Module boundaries | `ModularityTest` (3 tests) still green; no new module dependency |
| jqwik database | written to `${project.build.directory}/.jqwik-database`; no stray file in the repo |

Jenkins build **#5** ran the same gate on the pushed code commit `18f4d41` and finished
`SUCCESS` in **146,862 ms** (about 2 min 27 s):

| Jenkins evidence | Result |
|---|---|
| `./mvnw -B clean verify` in the pipeline | `BUILD SUCCESS`, 51 tests, 0 failures, 0 errors, 0 skipped |
| Test report | 51 tests published by the JUnit plugin (6 jqwik property methods: order 2, leg 1, booking 2, revision 1) |
| Artifact | `backend/target/laundry-backend-0.0.1-SNAPSHOT.jar` archived |
| Image | `laundry-backend:build-5` built (639,420,113 bytes) |
| Smoke test | container `/actuator/health` returned `{"groups":["liveness","readiness"],"status":"UP"}`; smoke container removed afterwards |
| Console tail | `Pipeline passed: jar archived, image laundry-backend:build-5 built and smoke-tested.` |

Compare with build #4 (Step 2, 4 tests, 156,872 ms): the pipeline definition is unchanged;
it simply picked up the new code commit and ran the extra tests. Build time varies with
network speed and the Maven cache, so treat the two durations as "about two and a half
minutes" rather than a performance comparison. The new jqwik jars were downloaded into
the Jenkins Maven cache during build #5 and are reused by later builds.

---

## 11. Exercises

1. **Read one table, then run one property.** Open `OrderStateMachine` and trace the
   happy path in section 4.5 by hand. Then run
   `.\mvnw.cmd -B test "-Dtest=OrderStateMachinePropertyTest"` and read the jqwik block:
   `tries = 10000`, `checks = 10000`, `edge-cases#total`, `seed`.
2. **Break a rule on purpose (then revert).** Remove the `PAID` guard in
   `OrderStateMachine.stateTransition` (or make `CONFIRM_DELIVERY` skip the guard), run
   the order property test, and observe jqwik shrink a command sequence to the smallest
   path that completes an unpaid order. Restore the guard and rerun.
3. **Add a non-rule, keep the machine pure.** Where would "quote expires after 24 hours"
   go? (Answer: not in the enum table; the application job sends `EXPIRE` based on the
   policy timestamp.) Where would "one `SENT` quotation per request" go? (A PostgreSQL
   partial unique index plus a transaction check in Step 4.)
4. **Try a corner case.** Place an `ADMIN` hold on a `COMPLETED` order, then call
   `CONFIRM_DELIVERY`: it is rejected because the state is terminal (and the hold also
   blocks it). Lift the hold and confirm the state is still `COMPLETED`.
5. **Compare vocabularies.** Open [the catalogue](../state-catalogue.md) and list any
   state whose outgoing commands are empty. Check the list is exactly the terminal states
   used in tests.

---

## 12. Glossary

| Term | Meaning |
|---|---|
| **State** | One value of a state enum describing where a thing is in its lifecycle. |
| **Command** | An imperative request to move a state machine (`COLLECT`, `ACCEPT`, ...); an event is a past fact published afterwards. |
| **Transition** | The one next state for a `(state, command)` pair. |
| **Guard** | A condition that must be true before a transition may occur (hold absent, payment recorded). |
| **Terminal state** | A state with no outgoing transitions; all commands are rejected there. |
| **Invariant** | A property true in every reachable state (e.g. `COMPLETED` implies `PAID`). |
| **Pure function** | A function whose result depends only on its inputs and which has no side effects. |
| **Record (Java)** | Immutable data class with generated constructor, accessors, `equals`, `hashCode`, `toString`; compact constructor validates invariants. |
| **Aggregate** | A domain object grouping fields and rules that change together (`LaundryOrder`). |
| **Property-based testing** | Testing universal properties on many generated inputs instead of only hand-written examples. |
| **jqwik** | Property-based test engine for JUnit 5 used in this repository. |
| **Try** | One generated input evaluated by a jqwik property (`tries = 10_000` = 10,000 generated inputs). |
| **Shrinking** | Automatic simplification of a failing input to the smallest counterexample. |
| **Seed** | Random seed recorded by jqwik to reproduce a generated run. |
| **Edge cases** | Small or special values jqwik mixes into generation (empty list, boundaries) to catch simple bugs. |
| **Test scope** | Maven dependency scope available only when compiling/running tests, excluded from the packaged jar. |

---

## 13. What comes next

**Step 4 - PostgreSQL 18 + PostGIS, Flyway migrations, persistence with Spring and
Testcontainers:** turn this catalogue into tables and entities (`orders`, `quotations`,
`inventory_revisions`, `inventory_confirmations`, transport legs, ...), enforce the
database-side rules (partial unique index for one `SENT` quotation per request, row lock
and triggers for locked revisions, state checks), and add integration tests with
Testcontainers. The pure machines from this step stay exactly as they are; application
services call them inside transactions and persist the result.

See [Step 4 - database foundation](04-database-and-persistence.md) for how these machines
are persisted, locked and guarded in PostgreSQL.

Then **Step 5** adds the `Money` value type and the double-entry ledger with its zero-sum
posting property test, writing to the `money_*` tables created in Step 4. Step 6 adds
identity, sessions, roles and security around these commands; the web layer will map
`IllegalTransitionException`, `ConcurrentUpdateException` and database constraint errors
to stable `409` problem responses.

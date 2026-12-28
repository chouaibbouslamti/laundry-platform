# ADR 018 - Exact money and a double-entry ledger

- **Status:** Accepted
- **Date:** 2026-12-27
- **Plan reference:** Phase 1 item 3 (money type, double-entry posting, policy and
  commission snapshots); section 4 data rules (money as `numeric(12,2)` plus currency;
  the ledger is double-entry and every posting sums to zero; a cash order debits
  `provider_receivable` and credits `platform_revenue` for the commission); section 3
  invariant: commission 10 % snapshotted on each order; north star: never change what
  someone already agreed to.

## Context

The platform handles money from the first day of the pilot. Customers pay providers in
cash at handover, and the platform earns a commission on each order. Three failures would
destroy trust in the books:

- **Rounding drift.** Binary floating point cannot represent `0.10` exactly, so sums of
  prices and rates slowly disagree with what a customer or accountant computes by hand.
- **Moving the goalposts.** If the commission is looked up from the "current" policy when
  a payment is recorded, changing the rate tomorrow silently rewrites what was agreed on
  yesterday's orders.
- **Unbalanced books.** A bug, a manual SQL statement or a future feature could write
  half a journal entry, a line in the wrong currency, or a negative amount, and nobody
  would notice until reconciliation.

The schema from Step 4 already has `money_commission_policies`,
`money_order_commission_snapshots`, `money_payments`, `money_ledger_accounts` and the
append-only `money_ledger_entries`. This decision records the Java rules, the cash flow
and the added database guards that turn those tables into an actual ledger.

## Decision

1. **Exact money value type in the shared kernel.** `shared.Money` is an immutable Java
   record of a `BigDecimal amount` and a `CurrencyCode`, never a `double`/`float`. Its
   compact constructor normalises the scale to exactly two decimal places and rejects
   amounts with more precision instead of rounding them silently; it limits the magnitude
   to `9999999999.99` to match `numeric(12,2)`. `plus`, `minus` and `compareTo` refuse
   mixed currencies. `times(BigDecimal)` multiplies exactly and rounds once to cents with
   `RoundingMode.HALF_UP` (commercial rounding, the rule the plan states for commission).
   `CurrencyCode` accepts exactly three uppercase ASCII letters, mirroring the database
   check `^[A-Z]{3}$`. No currency conversion is implemented.
2. **Commission terms are snapshotted when the order is created.** An order stores the
   commission rate and policy version that were current at creation
   (`fulfilment_orders.commission_rate` and `commission_policy_version`). In the same
   transaction that inserts the order, `OrderService` publishes `fulfilment.OrderCreated`;
   `money`'s `ApplyCommission` listens synchronously (`@EventListener`), reads the order
   through `FulfilmentApi.requireOrder`, recomputes the commission from the order's own
   rate and base, and inserts one immutable snapshot per order. A later policy version
   affects new orders only. If the snapshot cannot be written, the order insert rolls
   back with it. Before recording cash, `money` ensures the snapshot exists and verifies
   it still matches the order's agreed terms (idempotent repair, not re-pricing).
3. **Cash is recorded in one transaction, in a fixed order.** `MoneyApi.recordCash`
   (implemented by `MoneyService` → `RecordCashPayment`) runs as a single transaction:
   1. `FulfilmentApi.recordCashPayment` locks the order row (`SELECT ... FOR UPDATE`),
      applies the pure order command `RECORD_CASH_PAYMENT` (blocked on hold, wrong state
      or already paid) and sets payment status to `PAID`;
   2. the commission snapshot is loaded (or repaired from the order's terms);
   3. one payment row is inserted (`money_payments.order_id` is unique);
   4. when the commission is positive, a balanced journal posting is appended: DEBIT
      `provider_receivable` (asset: commission the provider owes the platform) and CREDIT
      `platform_revenue` (revenue earned by the platform), both for the commission amount
      in the order's currency. A zero commission records the payment and moves the order
      to `PAID` without a posting, because journal lines must be positive.
   Any failure anywhere rolls the whole transaction back, so an order is never `PAID`
   without its payment and commission, and vice versa.
4. **Cash-first: no provider earnings are credited.** Because the customer pays the
   provider directly, the platform never holds the customer's money: the provider keeps
   the cash minus the commission. `money_earnings` stays unused for cash orders; the
   ledger records only what the provider owes the platform. Payouts (`holdPayout()` in
   the plan's public contract) and provider earnings belong to online payments, when the
   platform actually holds money owed to providers; they are deliberately deferred.
5. **Double-entry invariant enforced in Java and again in PostgreSQL.** The pure domain
   types enforce it before any SQL: `PostingLine` requires a positive `Money` and an
   explicit `DEBIT`/`CREDIT` direction; `LedgerPosting` requires at least two lines, one
   currency across all lines, and `debitTotal == creditTotal` (the posting sums to zero).
   Migration `V010` adds a deferred constraint trigger on `money_ledger_entries` that
   groups lines by `posting_id` at `COMMIT`, requires exactly one currency and equal debit
   and credit totals, and raises SQLSTATE `23514` otherwise. It is deferred because lines
   of one posting are inserted one by one inside a transaction and the posting is only
   complete at commit. `V010` also makes `money_order_commission_snapshots` append-only
   with the existing `shared_reject_append_only_mutation()` function and adds the
   partial index `money_ledger_entries_order_idx` on `money_ledger_entries(order_id)
   WHERE order_id IS NOT NULL`.
6. **A reconciliation canary.** `MoneyApi.reconciliationMismatches()` (backed by
   `LedgerRepository.findUnbalancedPostingIds()`) lists postings that do not balance or
   mix currencies. In a healthy database it is always empty because `V010` rejects such
   rows at commit; it stays as a cheap read-only check for a future scheduled job and as
   an assertion in integration tests.
7. **The public money contract is an interface, not the tables.** Other modules call
   `MoneyApi` (`recordCash`, `post`, `commissionFor`, `reconciliationMismatches`), whose
   monetary amounts are `Money` values, never raw floating-point numbers. `MoneyService` is the single
   implementation bean and delegates to focused application services, each owning its
   transaction boundary. `FulfilmentApi` (`requireOrder`, `recordCashPayment`) is the
   matching narrow contract `money` uses to read the order and move it to paid.

## Consequences

- Every posting that commits is balanced in exactly one currency, whether it came from
  `PostingRequest`, `recordCash` or raw SQL. The 10,000-try property test proves the Java
  rule for arbitrary generated lines; the integration test proves the database rule with
  raw JDBC, including a mixed-currency pair whose digits are equal (10.00 MAD vs 10.00
  EUR).
- Changing the commission rate is a new policy version and never rewrites old orders or
  existing snapshots; snapshots are immutable even for the table owner because triggers
  run before row changes.
- Recording cash twice is rejected by the pure state machine before any write; two
  concurrent attempts serialize on the order's row lock, so exactly one payment row and
  one journal posting exist. The unique `order_id` on `money_payments` is a second line of
  defence.
- All-or-nothing consistency comes from the single transaction and Spring's default
  `REQUIRED` propagation: the nested `@Transactional` calls join the transaction opened by
  `RecordCashPayment.recordCash`. No outbox, no compensating delete, no partial state.
- The synchronous Spring event keeps `fulfilment` free of any dependency on `money`
  (acyclic modules) and makes order + snapshot atomic. It is not durable by itself; Step 6
  layers the Spring Modulith event publication registry on top for events that must be
  delivered after commit.
- The ledger has no account-balance table or reporting view yet; balances are computed
  from entries. Online payments, refunds, payouts, provider earnings and a scheduled
  reconciliation job remain for later steps.
- `Money` covers amounts up to `9,999,999,999.99` with two decimals and no currency
  conversion; currencies with different minor units (for example JPY with zero decimals)
  would need a policy decision before being added.

## Alternatives rejected

- **`double`/`float` for money.** Faster to type, wrong for accounting: `0.1 + 0.2` is
  not `0.3` in binary floating point, and rounding errors accumulate in ledger sums.
- **Passing raw `BigDecimal` and `String currency` around.** Every method would have to
  re-check currency equality, scale and sign; a value object makes those mistakes
  impossible to express.
- **Signed amounts instead of `DEBIT`/`CREDIT`.** A negative credit and a positive debit
  mean the same thing mathematically but read badly in audit trails and invite sign
  mistakes. Explicit direction plus a strictly positive amount mirrors the database check.
- **Looking up the latest commission policy when paying.** Silent repricing of existing
  orders, breaking the promise "never change what someone already agreed to".
- **Snapshotting the commission only when cash is recorded.** The commission terms must
  exist from the moment the order exists (and from the moment a quotation was accepted);
  creating the snapshot in the same transaction as the order makes that guarantee atomic.
- **Crediting `provider_earnings` and a platform payable for cash orders.** The platform
  never receives the cash, so it owes the provider nothing and would be inventing a
  liability it cannot settle. The receivable from the provider is the true position.
- **Checking balance with an immediate per-row trigger.** The first inserted line of a
  two-line posting would already be unbalanced. A deferred constraint trigger checks the
  completed posting once at commit.
- **Relying only on Java validation.** Raw SQL, a future script or a bug could bypass the
  service; the trigger enforces the invariant at the last line of defence.
- **Multi-currency postings with an implicit exchange rate.** A balanced 10 MAD debit
  against 10 EUR credit is not zero economically. Currency conversion would be its own
  explicit posting with recorded rates, not a hidden rule.

## Follow-ups

- Online payments and refunds (`PaymentGateway`, `money_refunds`), provider earnings and
  payouts, and the deferred `holdPayout()` contract.
- Scheduled reconciliation job and metrics/alerting around `reconciliationMismatches()`.
- Reporting queries or views for account balances and provider statements.
- Admin workflow to publish a new commission policy version (insert-only, audited).
- HTTP endpoints and problem-detail mapping for money exceptions in Phase 2.

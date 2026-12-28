# Step 5 - Exact money, commission snapshots and the double-entry ledger

## 1. Why this step exists

After Step 4 the platform had tables for money, but no rules about money in Java. The
schema could store a commission snapshot and append ledger lines, yet nothing computed
the commission, nothing kept the books balanced, and nothing stopped a raw SQL client
from committing half an entry. Phase 1 item 3 of the plan asks for the missing piece:

> Money type, double-entry posting, policy and commission snapshots.

The exit criterion for Phase 1 is blunt: **postings balance**. That has to be true for
every order, not only for the example an engineer typed into a test.

Three separate problems are solved here:

1. **Representing money without losing cents.** A price, a rate and a commission are
   exact decimal ideas. Binary floating point cannot represent most decimal fractions
   exactly, so the platform must never use `double` for money.
2. **Remembering what was agreed.** The commission rate is 10 % at launch. A policy
   change later must price new orders only; an existing order must keep the rate and
   policy version it was created with. "Never change what someone already agreed to" is a
   ground rule of the whole project, and it applies to commission as much as to locked
   custody revisions.
3. **Keeping a ledger that cannot lose track.** At launch the customer pays the provider
   in cash at handover. The platform never touches that cash. So what does the platform
   earn, and who owes whom? The answer is recorded as a **double-entry journal posting**:
   the provider owes the platform a commission (an asset called `provider_receivable`),
   and the platform has earned revenue (`platform_revenue`). Every posting debits and
   credits the same total, so the books balance by construction.

A fourth, smaller theme is testing. Example tests check the cases we thought of. A
**property-based test** with jqwik checks a rule over thousands of randomly generated
inputs and shrinks any failure to a minimal counterexample. Step 3 used properties for
the state machines; Step 5 uses them for arithmetic and for the ledger balance rule.

The plan names the proof explicitly: a `money/LedgerBalancePropertyTest.java` that runs
10,000 random cases and shows every accepted posting sums to zero.

---

## 2. What was built at a glance

| Area | Files / result |
|---|---|
| Shared value types | `shared.CurrencyCode`, `shared.Money`, `shared.ClockConfiguration` |
| Fulfilment public contract | `fulfilment.FulfilmentApi` (`requireOrder`, `recordCashPayment`), `fulfilment.OrderSummary`, `fulfilment.OrderCreated`; `OrderService` now implements the API and publishes the event; `NewOrder` carries `commissionPolicyVersion` |
| Money public contract | `money.MoneyApi` (`recordCash`, `post`, `commissionFor`, `reconciliationMismatches`), `PaymentReceipt`, `CommissionSnapshot`, `PostingRequest`, `PostingReceipt` |
| Money domain (pure) | `money.internal.domain`: `AccountKind`, `EntryDirection`, `AccountCodes`, `LedgerAccount`, `PostingLine`, `LedgerPosting`, `CommissionPolicy`, `Commission`, `PaymentMethod`, `PaymentStatus`, `Payment`, `LedgerEntry` |
| Money persistence | `money.internal.persistence`: `PaymentRepository`/`PaymentRecord`, `CommissionRepository`/`CommissionPolicyRecord`, `LedgerRepository` |
| Money application services | `money.internal.app`: `ApplyCommission`, `PostLedgerEntry`, `LedgerReconciliation`, `RecordCashPayment`, `MoneyService` |
| Migration | `V010__money_integrity_guards.sql`: append-only commission snapshots, deferred constraint trigger that checks every ledger posting at commit, partial index on `money_ledger_entries(order_id)`; schema now has **10 migrations** |
| Unit tests | `CurrencyCodeTest` (2), `MoneyTest` (7), `MoneyPropertyTest` (4 properties, 3,500 tries), `CommissionTest` (7), `LedgerPostingTest` (8), `PaymentTest` (4), `LedgerBalancePropertyTest` (4 properties, 26,000 tries) = **36 new non-database tests** |
| Integration tests | `money.internal.app.MoneyIntegrationTest` (9 tests against Testcontainers PostgreSQL 18 + PostGIS) = **9 new database tests** |
| Totals | **45 new tests → 118 tests**; property cases **81,500** in total (52,000 from Step 3 + 29,500 new) |
| Documentation | this guide, [ADR 018](../adr/018-exact-money-and-double-entry-ledger.md), updated [data model](../data-model.md), module package docs and indexes |
| Modularity test | now verifies production classes only (`src/main/java`); see section 9.3 |

`ModularityTest` stays green: `money` depends only on `fulfilment`'s public package and
`shared`; `fulfilment` does not depend on `money` at all. It announces the order through
an event instead.

---

## 3. Money is not a number

### 3.1 Why not `double` or `float`?

Java's `double` is a binary floating-point number: it stores values as powers of two.
Most decimal fractions have no exact binary representation, exactly like `1/3` has no
exact decimal representation. Try it in `jshell`:

```text
jshell> 0.1 + 0.2
$1 ==> 0.30000000000000004
jshell> 0.1 + 0.2 == 0.3
$2 ==> false
jshell> BigDecimal.valueOf(0.1 + 0.2)
$3 ==> 0.30000000000000004
```

For a price list this looks harmless after formatting. For accounting it is not: a
rounding error of one cent that appears once can be multiplied, summed and compared
until a balance disagrees with the database, or two equal amounts fail an equality check
and a payment is recorded twice.

Money in this project is always represented by `java.math.BigDecimal`: an arbitrary
precision decimal number. PostgreSQL's `numeric(12,2)` is the matching exact decimal
type. The conversion between them is exact.

### 3.2 `BigDecimal` has traps of its own

`BigDecimal` is exact, but using it carelessly still produces wrong results:

- **`new BigDecimal(0.1)`** takes the exact binary value of the `double` literal
  (`0.1000000000000000055511151231257827021181583404541015625`). Always construct from a
  `String` or use `BigDecimal.valueOf(...)`. Our `Money.of("150.00", ...)` takes a
  string; persistence maps `ResultSet.getBigDecimal(...)` directly from PostgreSQL's
  `numeric`.
- **Scale matters for `equals`.** `new BigDecimal("10.0").equals(new BigDecimal("10.00"))`
  is `false` because `equals` compares scale as well as value; `compareTo` returns 0.
  `Money` resolves this by normalising every amount to scale 2 in its constructor, so
  two `Money` values with the same currency and value are always `equals`.
- **Division can be non-terminating** (`1 / 3`). `Money` deliberately has no `divide`
  operation yet; multiplication by a rate uses a finite exact product and one explicit
  rounding step.
- **Implicit rounding hides bugs.** `setScale(2)` without a `RoundingMode` throws; with
  `HALF_UP` it silently rounds. `Money` chooses deliberately: the constructor uses
  `RoundingMode.UNNECESSARY` so an amount typed with three decimals (`10.005`) is
  **rejected**, while `times(factor)` rounds the computed product with `HALF_UP` because
  a percentage of a price is expected to produce fractions of a cent.

### 3.3 `CurrencyCode`: an amount is meaningless without its currency

`shared.CurrencyCode` is a record wrapping a three-uppercase-letter code:

```java
public record CurrencyCode(String value) {
  private static final Pattern THREE_UPPERCASE_LETTERS = Pattern.compile("[A-Z]{3}");
  public static final CurrencyCode MAD = new CurrencyCode("MAD");
  public static final CurrencyCode EUR = new CurrencyCode("EUR");
  public static final CurrencyCode USD = new CurrencyCode("USD");

  public CurrencyCode {
    Objects.requireNonNull(value, "value");
    if (!THREE_UPPERCASE_LETTERS.matcher(value).matches()) {
      throw new IllegalArgumentException(...);
    }
  }

  public static CurrencyCode of(String value) {
    return new CurrencyCode(value);
  }
}
```

- It mirrors the database check `char(3) CHECK (currency ~ '^[A-Z]{3}$')` used on every
  money column.
- `MAD` (Moroccan dirham) is the launch currency; `EUR` and `USD` are accepted by the
  rule and used in tests to prove mixed-currency arithmetic is refused.
- It performs **no currency conversion**. Converting would require an explicit exchange
  rate and a separate operation, never an implicit one when two amounts meet.

### 3.4 `Money`: a self-validating value object

`shared.Money` is a Java record with a compact constructor that enforces every invariant
at construction:

```java
public record Money(BigDecimal amount, CurrencyCode currency) implements Comparable<Money> {
  private static final int SCALE = 2;
  private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

  public Money {
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(currency, "currency");
    try {
      amount = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException tooPrecise) {
      throw new IllegalArgumentException(
          "Money has at most two decimal places, got: " + amount.toPlainString(), tooPrecise);
    }
    if (amount.abs().compareTo(MAX_AMOUNT) > 0) {
      throw new IllegalArgumentException(
          "Money must be between -" + MAX_AMOUNT + " and " + MAX_AMOUNT + ", got: " + amount);
    }
  }
  // zero, of, plus, minus, times, negated, isZero, isPositive, isNegative, compareTo ...
}
```

Line by line:

- **Record** — immutable value object: two `Money` objects with the same amount and
  currency are equal, and there is no setter. "Value object" means an object defined by
  its value, not by an identity or a row id.
- **`amount = amount.setScale(2, RoundingMode.UNNECESSARY)`** — reassigns the record
  component inside the compact constructor (the compiler inserts the field assignment
  after the body). The scale is always exactly 2, so `"150"`, `"150.0"` and `"150.00"` all
  become `150.00`. A third decimal throws `ArithmeticException`, which is rethrown as a
  clear `IllegalArgumentException`.
- **`MAX_AMOUNT` = `9,999,999,999.99`** — `numeric(12,2)` holds 12 digits total, 2 after
  the decimal point: 10 digits before it. Rejecting larger values in Java gives a clear
  domain error before PostgreSQL says "numeric field overflow".
- **The sign may be negative.** `Money` allows negative amounts because signed sums
  (debits minus credits, "net") are useful in tests and arithmetic. Places that must not
  accept a negative amount check it themselves: `PostingLine` requires `isPositive()`,
  `Payment` and `CommissionPolicy.commissionOn` reject non-positive/non-negative values.

Operations:

| Method | Rule |
|---|---|
| `plus(other)` | exact sum; throws if currencies differ |
| `minus(other)` | exact difference; throws if currencies differ |
| `times(BigDecimal factor)` | exact product then `setScale(2, HALF_UP)`; result checked against the max |
| `negated()` | same amount with the opposite sign |
| `compareTo(other)` | compares numeric value; throws if currencies differ |
| `isZero()`, `isPositive()`, `isNegative()` | `signum()` checks |
| `toString()` | `"150.00 MAD"` |

#### Rounding: `HALF_UP` in one example

The platform commission at launch is 10 %, stored as `0.1000` with four decimals. On a
price of `100.05 MAD` the exact product is `10.005`:

- `10.005` is exactly halfway between `10.00` and `10.01`;
- `RoundingMode.HALF_UP` rounds "half away from zero", giving `10.01`;
- `100.04 * 0.1000 = 10.004` rounds to `10.00`;
- for negative numbers `-10.005` rounds to `-10.01` (away from zero).

`HALF_UP` is the commercial rounding rule the plan describes for commissions. Crucially
it is applied **once**, to the exact product, never to intermediate rounded values: for
example compute `price * rate` as one BigDecimal multiplication and round at the end. This
is also why `CommissionPolicy.commissionOn` simply delegates to `Money.times(rate)`.

#### Why currency mismatches throw instead of converting

`requireSameCurrency` throws an `IllegalArgumentException` mentioning both currencies:

```java
Money dirhams = Money.of("10.00", CurrencyCode.MAD);
Money euros = Money.of("10.00", CurrencyCode.EUR);
dirhams.plus(euros); // IllegalArgumentException: Cannot combine MAD and EUR without a conversion rate
```

There is no implicit exchange rate, so a bug that mixes two orders in different
currencies fails loudly instead of producing a plausible wrong number.

### 3.5 What `Money` deliberately does not do

- **No currency conversion.** A future FX operation would need a dated rate and an
  explicit policy.
- **No allocation/splitting** ("divide 100 MAD across three lines without losing a
  cent") yet; that arrives if a use case needs it, with its own tests.
- **No formatting for humans.** `toString()` is for logs and error messages; French and
  Arabic formatting belongs to the web layer.
- **No currency-specific minor units.** `MAD`, `EUR` and `USD` all have two decimals;
  a zero-decimal currency such as JPY would need a deliberate change (the database is
  fixed at `numeric(12,2)` too).

### 3.6 Tests: examples plus properties

`shared.MoneyTest` (7 example tests) pins the rules at the boundaries:

- parsing `"150"` equals `150.00`; `"10.005"` is rejected with "two decimal places";
- `9999999999.99` is accepted, `10000000000.00` is rejected; negative bounds too;
- `150.00 + 0.10 = 150.10` and `0.10 + 0.10 + 0.10 = 0.30` (not `0.30000000000000004`);
- adding, subtracting or comparing `MAD` with `EUR` throws;
- `100.05 * 0.1000 = 10.01`, `100.04 * 0.1000 = 10.00`, `12.35 * 0.1000 = 1.24`,
  `12.34 * 0.1000 = 1.23`, `-10.05 * 0.1000 = -1.01`, and the product keeps `MAD`;
- zero, negation and ordering.

`shared.MoneyPropertyTest` then checks four properties over thousands of generated
amounts (section 8 explains jqwik; here is what is proven):

| Property | Tries | What it asserts |
|---|---|---|
| `additionIsCommutativeAndUndoneBySubtraction` | 1,000 | `a + b == b + a`, `(a + b) - b == a`, `(a + b) - a == b` |
| `linearCombinationsMatchIndependentDecimalMath` | 1,000 | `a + b - c` equals the same expression computed directly on `BigDecimal`, keeps scale 2 and currency |
| `timesRoundsToTheNearestCentWithHalfUp` | 1,000 | `amount × rate` is within `0.005` of the exact product; when the exact product sits exactly on a half cent, `HALF_UP` moves away from zero |
| `mixingCurrenciesAlwaysFails` | 500 | for a MAD amount mixed with EUR (`plus`, `compareTo`) or USD (`minus`), the operation throws |

Amounts are generated in whole cents between `-1,000,000.00` and `+1,000,000.00` so
sums and products stay inside the `numeric(12,2)` range and the properties test
arithmetic, not the upper bound. Rates are generated from `0.0000` to `1.0000` in steps of
`0.0001`, the same shape as a commission policy.

---

## 4. Double-entry bookkeeping in plain terms

### 4.1 The idea in one paragraph

Double-entry bookkeeping records every economic event as a **journal posting** with at
least two **lines**. Each line touches one **account** and goes on one side: **DEBIT** or
**CREDIT**. A posting is valid only when the total of its debit lines equals the total of
its credit lines. Nothing is created or destroyed: if one account gains value, another
account records where that value came from. The ledger is the append-only list of all
lines; account balances are computed by summing them.

### 4.2 Accounts and the meaning of debit and credit

"Debit" and "credit" are not "good" and "bad"; they simply mean the left and right side
of an account. The classic five account kinds and the side that increases each one:

| Account kind | Examples here | Increases with |
|---|---|---|
| `ASSET` | `provider_receivable` — money the provider owes the platform | DEBIT |
| `LIABILITY` | (future) money the platform owes providers | CREDIT |
| `REVENUE` | `platform_revenue` — commission earned | CREDIT |
| `EXPENSE` | (future) refunds, compensation costs | DEBIT |
| `EQUITY` | (future) owner's stake | CREDIT |

`money_ledger_accounts` is the **chart of accounts**, seeded by `V007` with the two
accounts needed for the cash-first launch:

| Code | Name | Kind |
|---|---|---|
| `provider_receivable` | Provider commission receivable | `ASSET` |
| `platform_revenue` | Platform commission revenue | `REVENUE` |

### 4.3 The cash-first story: a 150 MAD order

At launch the customer hands **150.00 MAD in cash** to the provider when picking up clean
laundry. The platform is not in the cash path. Its 10 % commission — `15.00 MAD` — is
owed **by the provider to the platform**. In ledger terms:

| # | Account | Kind | Direction | Amount |
|---|---|---|---|---|
| 1 | `provider_receivable` | ASSET | DEBIT | 15.00 MAD |
| 2 | `platform_revenue` | REVENUE | CREDIT | 15.00 MAD |

Reading it aloud:

- **DEBIT `provider_receivable` 15.00 MAD** — the platform now has a right to receive
  15.00 MAD from the provider; an asset went up.
- **CREDIT `platform_revenue` 15.00 MAD** — the platform earned 15.00 MAD of commission
  revenue; revenue went up.
- Debit total (15.00) = credit total (15.00). The posting sums to zero.

`T`-account view:

```text
provider_receivable (ASSET)              platform_revenue (REVENUE)
DEBIT    | CREDIT                         DEBIT    | CREDIT
15.00    |                                 | 15.00
```

#### Why `money_earnings` is not credited for cash orders

If a customer pays **online**, the platform receives 150.00 and owes the provider 135.00.
Then crediting a provider-earnings/liability account makes sense. With **cash**, the
provider already holds the 135.00 and the 15.00 commission; the platform holds nothing.
Recording "provider earnings" would invent money the platform does not hold and cannot
pay out. So for cash orders the ledger records only the provider's debt to the platform,
and `money_earnings` stays unused until online payments and payouts exist. That is exactly
the plan's rule: *a cash order debits `provider_receivable` and credits
`platform_revenue` for the commission*.

### 4.4 Zero-sum, one currency per posting

Two precise rules define a valid posting in this system:

1. **Single currency.** Every line of one posting uses the same `CurrencyCode`. A DEBIT
   of 10.00 MAD against a CREDIT of 10.00 EUR has equal digits but is not balanced
   economically; accepting it would corrupt every per-currency sum. Mixed-currency
   events must be represented by explicit postings per currency (with recorded exchange
   rates if conversion ever exists).
2. **Zero-sum.** Interpreting DEBIT as `+amount` and CREDIT as `-amount`:

   ```text
   sum(signed lines) = totalDebit - totalCredit = 0
   ```

   Equivalently `totalDebit == totalCredit`. A posting with fewer than two lines can
   never satisfy this with positive lines, so **at least two lines** are required.

The zero-sum form is the one the plan asks the property test to prove ("every posting sums
to zero"). The debit/credit form is the one the database trigger checks. They are the same
statement when there is a single currency.

### 4.5 A posting is not a payment

These are related facts, recorded separately on purpose:

- **`money_payments`** answers *"how and when was this order paid?"* — one row per order,
  method `CASH`, status `RECORDED`, recorder, timestamp.
- **`money_ledger_entries`** answers *"what does the platform owe and earn as a result?"*
  — journal lines, append-only, linked to the order.

A zero-commission order can have a payment with **no** ledger posting (there is nothing to
debit or credit). A future refund would add a **new** posting; ledger lines are never
edited or deleted.

### 4.6 The pure domain types

All of these live in `money.internal.domain` and import only `shared` (no Spring, no
JDBC), so they are plain Java objects testable in milliseconds.

#### `PostingLine`

```java
public record PostingLine(String accountCode, EntryDirection direction, Money amount) {
  public PostingLine {
    Objects.requireNonNull(accountCode, "accountCode");
    if (accountCode.isBlank()) {
      throw new IllegalArgumentException("accountCode must not be blank");
    }
    Objects.requireNonNull(direction, "direction");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A ledger line amount must be positive, got: " + amount);
    }
  }
}
```

- **Strictly positive amount plus explicit direction.** There is no "credit of -15.00".
  The side is carried by `DEBIT`/`CREDIT`, matching the database check `amount > 0`.
- The line names its account by **stable code** (`provider_receivable`), not by a
  database UUID; `PostLedgerEntry` resolves codes to account ids at posting time. A
  misspelled or unknown code is rejected before any row is written.

#### `LedgerPosting`

```java
public record LedgerPosting(UUID orderId, String description, List<PostingLine> lines) {
  public LedgerPosting {
    Objects.requireNonNull(orderId, "orderId");
    Objects.requireNonNull(description, "description");
    if (description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }
    Objects.requireNonNull(lines, "lines");
    lines = List.copyOf(lines);
    if (lines.size() < 2) {
      throw new IllegalArgumentException("A ledger posting needs at least two lines, got: " + lines.size());
    }
    CurrencyCode currency = lines.getFirst().amount().currency();
    Money debitTotal = Money.zero(currency);
    Money creditTotal = Money.zero(currency);
    for (PostingLine line : lines) {
      if (!line.amount().currency().equals(currency)) {
        throw new IllegalArgumentException("All lines of a posting must share one currency: ...");
      }
      if (line.direction() == EntryDirection.DEBIT) {
        debitTotal = debitTotal.plus(line.amount());
      } else {
        creditTotal = creditTotal.plus(line.amount());
      }
    }
    if (!debitTotal.equals(creditTotal)) {
      throw new IllegalArgumentException("Posting is unbalanced: debit " + debitTotal + " != credit " + creditTotal);
    }
  }

  public CurrencyCode currency() { return lines.getFirst().amount().currency(); }
  public Money debitTotal() { /* sums DEBIT lines */ }
  public Money creditTotal() { /* sums CREDIT lines */ }
}
```

Points worth noticing:

- **An unbalanced `LedgerPosting` cannot exist in memory.** Every code path that posts
  to the ledger must first build one of these, so the invariant is checked once in a
  pure place rather than repeated in services.
- **`List.copyOf(lines)`** makes a defensive immutable copy. A caller cannot add or
  remove lines after validation (for example to sneak in an unbalanced line), and
  `list.copyOf` also rejects null elements.
- **`lines.getFirst()`** uses Java 21+ `SequencedCollection`; the project targets Java 25.
- **`currency()`, `debitTotal()`, `creditTotal()`** are derived, not stored, so they can
  never disagree with the lines.
- There is no "posting id" in this in-memory type: the id is generated by PostgreSQL
  when the lines are appended (`SELECT uuidv7()`), and every line of one posting shares
  that id.

#### Other domain types

| Type | Role |
|---|---|
| `AccountKind` | `ASSET`, `LIABILITY`, `REVENUE`, `EXPENSE`, `EQUITY` |
| `EntryDirection` | `DEBIT`, `CREDIT` |
| `AccountCodes` | constants `PROVIDER_RECEIVABLE = "provider_receivable"`, `PLATFORM_REVENUE = "platform_revenue"` |
| `LedgerAccount` | `id`, `code`, `name`, `kind` read from `money_ledger_accounts` |
| `LedgerEntry` | one persisted journal line joined with its account code: `id`, `postingId`, `accountCode`, `direction`, `amount`, `orderId`, `description`, `createdAt` |
| `CommissionPolicy` | `version`, `rate` (4 decimals, 0 to 1), `commissionOn(base)` (section 5) |
| `Commission` | policy + base + amount; constructor recomputes and rejects a mismatch |
| `PaymentMethod` | `CASH`, `CARD`, `ONLINE` |
| `PaymentStatus` | `PENDING`, `RECORDED`, `DISPUTED`, `REFUNDED` |
| `Payment` | immutable payment row (section 6.5) |

### 4.7 Tests for the ledger types

`money.LedgerPostingTest` (8 tests) covers:

- a balanced two-line posting has one currency, equal totals, a zero net;
- a multi-line posting (two debits 7.00 + 3.00, one credit 10.00) is accepted;
- zero lines or one line is rejected ("at least two lines");
- 15.00 debit vs 15.01 credit is rejected ("unbalanced");
- 15.00 MAD debit vs 15.00 EUR credit is rejected ("currency");
- zero or negative line amounts are rejected ("positive");
- blank descriptions and account codes are rejected;
- the line list is defensively copied and cannot be cleared.

The general case is covered by `LedgerBalancePropertyTest` in section 8.

---

## 5. Commission policies and snapshots

### 5.1 A rate is versioned data

`money_commission_policies` holds one row per version. Migration `V007` seeds version 1
with rate `0.1000` (10 %). The table allows any `numeric(5,4)` between 0 and 1; a new
rate is inserted as a new row with a higher version, never by editing the old row (the
same "new version, never edit" habit as policies and custody revisions).

`CommissionPolicy`:

```java
public record CommissionPolicy(int version, BigDecimal rate) {
  private static final int SCALE = 4;

  public static CommissionPolicy initial() { return new CommissionPolicy(1, new BigDecimal("0.1000")); }

  public CommissionPolicy {
    if (version <= 0) throw new IllegalArgumentException("Commission policy version must be > 0, got: " + version);
    Objects.requireNonNull(rate, "rate");
    try {
      rate = rate.setScale(SCALE, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException tooPrecise) {
      throw new IllegalArgumentException("Commission rate has at most four decimal places, got: " + rate.toPlainString(), tooPrecise);
    }
    if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("Commission rate must be between 0 and 1, got: " + rate.toPlainString());
    }
  }

  public Money commissionOn(Money baseAmount) {
    Objects.requireNonNull(baseAmount, "baseAmount");
    if (baseAmount.isNegative()) {
      throw new IllegalArgumentException("Commission base must not be negative: " + baseAmount);
    }
    return baseAmount.times(rate);
  }
}
```

- Rate is normalised to scale 4 (`"0.1"` becomes `0.1000`, matching the database column
  `numeric(5,4)`); a fifth decimal is rejected.
- `0.0000` (0 %) and `1.0000` (100 %) are valid; negative rates and rates above 100 % are
  not.
- `commissionOn` rejects a negative base and delegates rounding to `Money.times`, so the
  `HALF_UP` rule lives in exactly one place.
- `Commission` (policy + base + amount) recomputes the amount in its constructor and
  throws "does not match" if a caller supplies inconsistent numbers; `Commission.of`
  builds a valid one.

### 5.2 The snapshot: "never change what someone already agreed to"

Suppose order A is created while policy version 1 (10 %) is active. Tomorrow the platform
inserts policy version 2 at 15 %. Order A must keep 10 %. Order B created after the
change gets 15 %.

The schema supports this with `money_order_commission_snapshots`, one row per order
(`order_id` unique), created at order creation with:

- `order_id` — the order it belongs to;
- `commission_policy_id` — foreign key to the policy version row (within the money
  module);
- `rate` — the rate copied from the policy at that moment;
- `base_amount` — the order's agreed price (the commission base);
- `commission_amount` — the rounded commission;
- `currency`.

Public `money.CommissionSnapshot` is the read model other modules see:

```java
public record CommissionSnapshot(
    UUID orderId, int policyVersion, BigDecimal rate, Money baseAmount, Money commissionAmount) {
  public CommissionSnapshot {
    // validates version > 0, rate scale 4 in [0, 1], non-negative base,
    // and RECOMPUTES commissionAmount = baseAmount.times(rate); mismatch throws
  }
}
```

Like `LedgerPosting`, a snapshot with inconsistent numbers cannot be constructed in
memory or loaded from the database without an exception. Note that `policyVersion` comes
from joining `money_commission_policies` on `commission_policy_id`, so a snapshot always
reports the policy version it was taken under.

### 5.3 The order stores the agreed terms as well

An order itself carries the commission terms agreed at creation. In Step 5:

- `NewOrder` (the insert command for `OrderRepository`) gained a last field
  `int commissionPolicyVersion`;
- `fulfilment_orders` already had `commission_rate` and `commission_policy_version`
  columns; `OrderRepository.create` now writes both;
- public `fulfilment.OrderSummary` exposes the safe subset of order facts other modules
  may read: `id`, `customerId`, `providerId`, `quotedAmount`, `commissionRate`,
  `commissionPolicyVersion`. Internal aggregate details (state, hold, payment status,
  processing step, version) stay inside `fulfilment`;
- `OrderRepository.findSummaryById` maps those columns and converts `quoted_amount` +
  `currency` into a `Money`.

Why store the terms on the order too? The order is the source of truth for "what was
agreed"; the snapshot is the money module's immutable accounting record derived from it.
When `ApplyCommission` builds the snapshot it reads these order fields, never
`findCurrentPolicy()`. It looks up the policy **by version** only to confirm that the
stored rate matches that version (a guard against inconsistent fixtures), then computes
`Commission.of(policy, order.quotedAmount())`.

### 5.4 How the snapshot is created: a synchronous domain event

`fulfilment` must not import `money` (that would make the module graph cyclic). Instead:

```java
// fulfilment/OrderService.java
@Transactional
public OrderRecord createOrder(NewOrder newOrder) {
  OrderRecord created = orders.create(newOrder);
  events.publishEvent(new OrderCreated(created.id()));
  return created;
}
```

```java
// money/internal/app/ApplyCommission.java
@EventListener
public void onOrderCreated(OrderCreated event) {
  ensureSnapshot(fulfilment.requireOrder(event.orderId()));
}
```

What happens, step by step:

1. `OrderService.createOrder` opens a transaction and inserts the order row.
2. It publishes `fulfilment.OrderCreated(orderId)` through Spring's
   `ApplicationEventPublisher`. `OrderCreated` is a tiny public record in the
   `fulfilment` root package.
3. Spring calls every matching `@EventListener` **synchronously on the same thread**.
   `ApplyCommission` is in `money`, which is allowed to depend on `fulfilment`'s public
   types.
4. `ApplyCommission` calls `FulfilmentApi.requireOrder(orderId)` (public contract, same
   transaction, so it sees the uncommitted order) and loads or computes the snapshot.
5. It inserts the snapshot with `INSERT ... ON CONFLICT (order_id) DO NOTHING` and reads
   the stored row back, verifying it equals the computed one.
6. When the listener returns, `createOrder` commits. If anything in step 4–5 throws, the
   exception propagates out of `createOrder`, the transaction rolls back, and **neither
   the order nor the snapshot exists**.

This is atomicity through a shared transaction, not a message queue. Spring's default
event behaviour is synchronous; there is no `@Async`, no thread pool, no after-commit
hook. That is deliberate for Step 5: the snapshot is not an optional side effect, it is
part of creating a valid order. Step 6 will add the Spring Modulith event publication
registry on top for events that must be delivered durably to other modules after
commit.

#### Is the listener idempotent?

The snapshot table has a unique `order_id`. `insertSnapshotIfAbsent` uses PostgreSQL's
`ON CONFLICT (order_id) DO NOTHING`, and `ApplyCommission` then reads the row back and
compares it with the computed snapshot. If two transactions ever raced, one insert wins
and the other reads the same row; if an existing snapshot disagrees with the order's
terms, an `IllegalStateException` is thrown instead of silently keeping bad data.

#### Repair before payment

`RecordCashPayment` calls `commissions.ensureSnapshot(paidOrder)` before inserting the
payment. Normally the snapshot already exists from creation, so this is a cheap read +
verification. If an order were somehow created without a snapshot (a data import, a
manually inserted row), the snapshot is created from the order's **agreed** terms — never
from the latest policy. This makes payment robust without weakening the snapshot rule.

### 5.5 What the tests prove

`money.CommissionTest` (7 tests) pins: initial policy is version 1 at `0.1000`; rounding
cases `100.05 → 10.01`, `100.04 → 10.00`, `12.35 → 1.24`, `0.05 → 0.01`, `0.04 → 0.00`;
0 % and 100 % are allowed; invalid version/rate/scale are rejected; negative base is
rejected; `Commission` rejects an inconsistent amount; `CommissionSnapshot` normalises
scale, recomputes and rejects mismatches including a currency mismatch, version 0 or
negative base.

`MoneyIntegrationTest` adds the database-level proofs:

- `orderCreationSnapshotsTheCommissionPolicy` — creating an order creates exactly one
  snapshot row with the 10 % / 15.00 MAD values and no payment; `commissionFor` on an
  unknown order throws `NoSuchElementException`.
- `newPolicyVersionDoesNotChangeExistingSnapshotAndSnapshotsAreImmutable` — inserts the
  next policy version at `0.1500`, creates a second order under it, and checks the first
  order still has version 1 / `0.1000` / `15.00` while the second has the new version /
  `0.1500` / `30.00` on a 200.00 order. It also issues raw SQL `UPDATE` and `DELETE` on
  snapshots and expects SQLSTATE `23514`. Recording cash on both orders posts 15.00 and
  30.00 respectively.

---

## 6. Recording a cash payment: one transaction, four steps

### 6.1 The flow

```text
MoneyApi.recordCash(orderId, recordedBy)
  └─ MoneyService.recordCash
       └─ RecordCashPayment.recordCash                      @Transactional (one transaction)
            1. FulfilmentApi.recordCashPayment(orderId)
                 ├─ SELECT ... FROM fulfilment_orders WHERE id = ? FOR UPDATE
                 ├─ LaundryOrder.apply(RECORD_CASH_PAYMENT)   pure state machine (Step 3)
                 └─ UPDATE fulfilment_orders ... SET payment_status = 'PAID'
            2. ApplyCommission.ensureSnapshot(paidOrder)     reads/verifies (or repairs) snapshot
            3. PaymentRepository.insertCash(...)             INSERT money_payments (order_id unique)
            4. if commission > 0:
                 PostLedgerEntry.postCommission(orderId, commission)
                   ├─ LedgerPosting (DEBIT provider_receivable, CREDIT platform_revenue)
                   └─ LedgerRepository.insertPosting         INSERT 2 lines, same posting_id
          return PaymentReceipt(...)
       COMMIT (the V010 deferred trigger checks the posting is balanced; then all rows become visible)
```

### 6.2 Step 1 — the order says whether cash may be recorded

`OrderService.recordCashPayment` is the fulfilment side of the public `FulfilmentApi`:

```java
@Override
@Transactional
public OrderSummary recordCashPayment(UUID orderId) {
  OrderRecord current = orders.findByIdForUpdate(orderId).orElseThrow(...);
  LaundryOrder next = current.order().apply(OrderCommand.RECORD_CASH_PAYMENT);
  orders.update(orderId, next, current.version());
  return requireOrder(orderId);
}
```

- **`findByIdForUpdate`** runs `SELECT ... FOR UPDATE`: two concurrent attempts on the
  same order are serialized by PostgreSQL.
- **`LaundryOrder.apply(RECORD_CASH_PAYMENT)`** is the pure Step 3 state machine. It
  allows the command only when the order is in a payable state (`READY_FOR_RETURN`,
  `DELIVERED_PENDING`, `DELIVERY_UNCONFIRMED`, `COMPLETED`), not on hold, and not already
  paid; otherwise it throws `IllegalTransitionException`. An already-paid order yields
  "cash payment already recorded"; a held order yields a hold message.
- **`orders.update`** writes the new `PAID` status with the optimistic `version` check.
- Unknown order id: `NoSuchElementException`.

Because the order row is locked until the transaction ends, a second concurrent caller
waits, then reads the committed `PAID` state and is rejected by the state machine. The
unique `order_id` and unique `posting_id` constraints remain as a second line of defense.

### 6.3 Step 2 — snapshot check

`commissions.ensureSnapshot(paidOrder)` returns the `CommissionSnapshot` agreed at order
creation, verifying that policy version, rate and base still match the order's terms. It
never re-reads the latest policy. If the row is missing it computes it from the order's
terms and inserts it with `ON CONFLICT DO NOTHING`, then verifies.

### 6.4 Step 3 — the payment row

`PaymentRepository.insertCash` inserts into `money_payments`:

```sql
INSERT INTO money_payments
  (order_id, method, status, amount, currency, recorded_by, recorded_at)
VALUES (:orderId, 'CASH', 'RECORDED', :amount, :currency, :recordedBy, :recordedAt)
RETURNING id, order_id, method, status, amount, currency, recorded_by, recorded_at,
          external_ref, version
```

- Amount = the order's quoted amount (`150.00 MAD` in our example); currency = the order
  currency.
- `recordedAt` comes from `clock.instant()` (section 6.6), converted to
  `OffsetDateTime` in UTC for JDBC; the column is `timestamptz`.
- `method = CASH`, `status = RECORDED`, `external_ref = NULL`.
- One row per order is enforced by the unique constraint on `order_id`.
- `RETURNING` gives the generated UUIDv7 `id` and default `version = 0` back in the same
  statement.

### 6.5 Step 4 — the commission posting

`RecordCashPayment` calls `ledger.postCommission(orderId, commission)` only when
`commission.commissionAmount().isPositive()`. `PostLedgerEntry.postCommission` builds:

```java
LedgerPosting posting = new LedgerPosting(
    orderId,
    "Platform commission on order " + orderId,
    List.of(
        new PostingLine(AccountCodes.PROVIDER_RECEIVABLE, EntryDirection.DEBIT, commission),
        new PostingLine(AccountCodes.PLATFORM_REVENUE, EntryDirection.CREDIT, commission)));
```

`PostLedgerEntry.post(LedgerPosting)` resolves both account codes to ids
(`LedgerRepository.findAccountByCode`; unknown code throws `IllegalArgumentException`),
then `LedgerRepository.insertPosting` runs:

1. `SELECT uuidv7()` — one fresh `posting_id` shared by all lines of the posting;
2. one `INSERT INTO money_ledger_entries` per line with that `posting_id`, account id,
   direction, positive amount, currency, `order_id` and description.

The database's `created_at` defaults to `now()`, so lines of the same posting are
appended in the same transaction. At commit, the deferred constraint trigger from `V010`
checks the complete posting (section 7.2).

**Zero commission.** If the order's agreed rate is `0.0000` (or the price so small that
`HALF_UP` rounds the commission to `0.00`), nothing is posted: `PostingLine` requires a
positive amount, so a 0.00 line is illegal. The payment is still recorded, the order is
still `PAID`, and `PaymentReceipt.ledgerPostingId()` is `Optional.empty()`. The zero-commission
integration test covers this.

### 6.6 The clock is a bean

`shared.ClockConfiguration` provides:

```java
@Configuration(proxyBeanMethods = false)
public class ClockConfiguration {
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
```

`RecordCashPayment` takes a `Clock` constructor parameter and calls `clock.instant()`.
Hard-coding `Instant.now()` would make time untestable; injecting a `Clock` lets a test
replace the bean with `Clock.fixed(...)` when a test needs a predictable timestamp. The
production bean uses UTC, matching `timestamptz` stored in UTC. The `PaymentReceipt`
returns the exact `recordedAt` written to the row.

### 6.7 The payment domain type

```java
public record Payment(
    UUID orderId, PaymentMethod method, PaymentStatus status, Money amount,
    UUID recordedBy, Instant recordedAt, String externalRef) {
  public Payment {
    // non-null order, method, status, positive amount
    // non-PENDING status requires recordedAt
    // RECORDED status requires recordedBy
  }

  public static Payment recordedCash(UUID orderId, Money amount, UUID recordedBy, Instant recordedAt) {
    return new Payment(orderId, PaymentMethod.CASH, PaymentStatus.RECORDED, amount, recordedBy, recordedAt, null);
  }
}
```

The type models the full table vocabulary (`CARD`/`ONLINE`, `PENDING`/`DISPUTED`/`REFUNDED`)
so later online payments can reuse the row shape, while `recordedCash` is the only factory
used now. Its rules mirror the database checks: positive amount, three-letter currency
through `Money`, and the "recorded payments need a recorder and time" convention.

### 6.8 The public API and receipts

`MoneyApi` is the only door into the money module:

| Method | Behaviour |
|---|---|
| `recordCash(orderId, recordedBy)` | full transaction above; returns `PaymentReceipt` |
| `post(PostingRequest)` | maps `Side` (`DEBIT`/`CREDIT`) and lines to a `LedgerPosting`, validates account codes, appends, returns `PostingReceipt` |
| `commissionFor(orderId)` | returns the stored `CommissionSnapshot`; `NoSuchElementException` if none |
| `reconciliationMismatches()` | returns posting ids that are unbalanced or mixed-currency; empty in a healthy database |

`PostingRequest(UUID orderId, String description, List<Line> lines)` with
`Line(String accountCode, Side side, Money amount)` is the request record; it protects its
shape (non-blank description and account code, non-null fields, immutable list) and lets
`LedgerPosting` enforce balance and currency. `PostingReceipt(postingId, debitTotal,
creditTotal)` validates that the two totals are equal. `PaymentReceipt(paymentId, orderId,
amount, recordedAt, commission, ledgerPostingId)` validates its own story: commission
belongs to the same order, its base equals the payment amount, and a positive commission
exists exactly when a ledger posting id is present.

`MoneyService` is the single `@Service` implementing `MoneyApi`; it only delegates to the
focused services (`RecordCashPayment`, `PostLedgerEntry`, `ApplyCommission`,
`LedgerReconciliation`), each of which owns its own `@Transactional` boundary. That keeps
each use case small and avoids a "god service".

#### What about `holdPayout()`?

The plan lists `recordCash()`, `post()` and `holdPayout()` as the money public contract.
`holdPayout()` is **deliberately deferred**. With cash paid directly to providers, the
platform holds no provider money, so there is no payout to hold; provider earnings and
payouts only exist once online payments put the platform in the cash path. The reason is
recorded in `money/package-info.java` and in ADR 018 so the missing method is a known,
intentional boundary rather than an oversight.

### 6.9 The nine integration tests

`money.internal.app.MoneyIntegrationTest` extends `PostgresTestSupport` and uses
`@SpringBootTest` against the shared Testcontainers PostgreSQL 18 + PostGIS database. It
is **not** `@Transactional` — each service call must commit for the database triggers
and the concurrency test to behave like production. Every test generates fresh random
UUIDs for request, quotation, customer, provider and actors, and reads the current policy
version before inserting a new one, because the container is shared across test classes.

| Test | What it proves |
|---|---|
| `orderCreationSnapshotsTheCommissionPolicy` | order creation → one snapshot 10 % / 15.00 MAD, no payment; unknown order → `NoSuchElementException`; `commissionFor` returns it |
| `cashPaymentDebitsReceivableCreditsRevenueAndMarksTheOrderPaid` | full receipt, order `PAID`, one `CASH`/`RECORDED` payment row, two ledger lines with same posting id and account directions, **zero earnings rows**, zero reconciliation mismatches |
| `recordingCashTwiceLeavesOnePaymentAndOnePosting` | second call throws `IllegalTransitionException` ("already recorded"); still 1 payment and 2 ledger lines (1 posting) |
| `cashCannotBeRecordedBeforeTheOrderIsPayableOrWhileOnHold` | early state throws; after reaching `READY_FOR_RETURN`, a `DISPUTE` hold throws "hold"; no payment, no ledger lines, order still `UNPAID`; snapshot untouched |
| `concurrentCashRecordingsCreateExactlyOnePaymentAndOnePosting` | two threads released by a `CyclicBarrier` call `recordCash` on one order: exactly one succeeds, one gets `IllegalTransitionException`; 1 payment, 2 lines, `PAID`, reconciliation empty |
| `newPolicyVersionDoesNotChangeExistingSnapshotAndSnapshotsAreImmutable` | policy v2 (`0.1500`) prices new orders only; old snapshot unchanged; raw SQL `UPDATE`/`DELETE` on snapshots rejected with SQLSTATE `23514`; cash on both orders posts 15.00 and 30.00 |
| `zeroCommissionRecordsThePaymentWithoutALedgerPosting` | policy `0.0000`: payment recorded, order `PAID`, `ledgerPostingId` empty, 0 ledger lines, reconciliation empty |
| `databaseRejectsUnbalancedAndMixedCurrencyPostingsAtCommit` | raw JDBC: single DEBIT line, 10.00 vs 9.99, and 10.00 MAD vs 10.00 EUR all fail at `commit()` with SQLSTATE `23514`; a balanced pair commits and is readable |
| `publicPostingApiPostsMultiLineEntriesAndRejectsInvalidRequests` | `MoneyApi.post` with 7.00 + 3.00 debits / 10.00 credit stores 3 lines linked to the order with description; unbalanced request and unknown account are rejected, nothing written for the unknown account |

---

## 7. Persistence and the database guards (`V010`)

### 7.1 Repositories

All three repositories use `JdbcClient` with explicit SQL, like Step 4.

**`CommissionRepository`** (table `money_commission_policies` and
`money_order_commission_snapshots`):

- `findPolicyByVersion(int)` / `findCurrentPolicy()` — `SELECT id, version, rate ...`
  (the latter adds `ORDER BY version DESC LIMIT 1`);
- `insertPolicy(CommissionPolicy)` — `INSERT ... RETURNING id` (used by tests; an admin
  workflow arrives later);
- `insertSnapshotIfAbsent(UUID policyId, CommissionSnapshot)` —
  `INSERT ... ON CONFLICT (order_id) DO NOTHING`, returns affected row count 0 or 1;
- `findSnapshot(UUID orderId)` — joins the policy table to expose `version`:
  ```sql
  SELECT s.order_id, p.version, s.rate, s.base_amount, s.currency, s.commission_amount
  FROM money_order_commission_snapshots s
  JOIN money_commission_policies p ON p.id = s.commission_policy_id
  WHERE s.order_id = :orderId
  ```
- `requireSnapshot(orderId)` — or throws `NoSuchElementException`.

**`PaymentRepository`** (table `money_payments`): `insertCash(...)` with `RETURNING`,
plus `findById` and `findByOrderId` for verification and future use. `PaymentRecord`
wraps the pure `Payment` with the optimistic `version`.

**`LedgerRepository`** (tables `money_ledger_accounts` and `money_ledger_entries`):

- `findAccountByCode`, `findAllAccounts`;
- `insertPosting(LedgerPosting, Map<String, UUID> accountIds)` — generates `posting_id`
  with `SELECT uuidv7()` and inserts each line;
- `findByPostingId`, `findByOrderId` — join accounts to return `LedgerEntry` rows in
  insertion order (`ORDER BY e.created_at, e.id`);
- `findUnbalancedPostingIds()` — the reconciliation query:
  ```sql
  SELECT posting_id
  FROM money_ledger_entries
  GROUP BY posting_id
  HAVING COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0)
         <> COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0)
      OR COUNT(DISTINCT currency) <> 1
  ```

Row mappers rebuild `Money` from `rs.getBigDecimal("amount")` and
`CurrencyCode.of(rs.getString("currency").trim())` — the `char(3)` column is blank-padded
by PostgreSQL, hence `trim()`. `OffsetDateTime` is converted to `Instant` for
`recorded_at`/`created_at`.

### 7.2 `V010`: deferred constraint trigger for balancing at commit

The full migration is short enough to read in one sitting:

```sql
CREATE TRIGGER money_order_commission_snapshots_append_only
    BEFORE UPDATE OR DELETE ON money_order_commission_snapshots
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();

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
```

Why a **deferred constraint trigger** and not an ordinary trigger?

- An ordinary `AFTER INSERT` row trigger fires immediately after the first line is
  inserted. At that moment the posting has one DEBIT line and no CREDIT line yet, so it
  looks unbalanced — a false failure.
- A `CREATE CONSTRAINT TRIGGER ... DEFERRABLE INITIALLY DEFERRED` runs at **COMMIT**
  (or at `SET CONSTRAINTS ALL IMMEDIATE`). By then every line of the posting has been
  inserted in the transaction, so the function can sum the complete posting.
- It is declared `FOR EACH ROW`, so if a posting has three lines the check runs three
  times at commit; that is cheap and idempotent. If any check fails, PostgreSQL aborts
  the commit and the entire transaction rolls back.
- The function uses `NEW.posting_id` to find all sibling lines, `FILTER (WHERE ...)`
  to compute both totals in one aggregate query, `COUNT(DISTINCT currency)` to enforce
  exactly one currency, and `USING ERRCODE = '23514'` (`check_violation`) so JDBC
  clients see a familiar constraint error and Spring translates it to
  `DataIntegrityViolationException`.
- A posting with zero lines cannot exist (there is no row to trigger on). A posting with
  only DEBIT lines has `credit_total = 0`, so it fails unless `debit_total = 0`, which is
  impossible because every line has `amount > 0`.

The trigger checks the database invariant for **every** writer: `PostLedgerEntry`, a
future feature, `psql`, a migration script, a bug. Java validation gives a good error
message before any SQL is sent; PostgreSQL gives the guarantee.

`money_ledger_entries` was already append-only since Step 4 (`BEFORE UPDATE OR DELETE`
trigger using `shared_reject_append_only_mutation()`). `V010` adds the same generic
function to `money_order_commission_snapshots`, so snapshots can be inserted and read but
never updated or deleted. The partial index on `order_id` (only rows that have an order)
supports lookups such as `findByOrderId`.

### 7.3 The old ledger test had to change for a good reason

`SchemaIntegrationTest` used to insert a single CREDIT ledger line to test the
append-only trigger. With `V010`, that transaction now fails at commit because the
posting is unbalanced — the new guard works. The test was updated to insert a balanced
DEBIT/CREDIT pair in one transaction (`insertBalancedLedgerPosting`) before testing
`UPDATE` and `DELETE` rejection, and its applied-migration count now expects **10**
instead of 9. This is a normal consequence of strengthening an invariant: update the
test to satisfy the real rule, never weaken the rule to keep the old test.

### 7.4 Reconciliation canary

`LedgerReconciliation.mismatchedPostings()` delegates to
`LedgerRepository.findUnbalancedPostingIds()`, exposed publicly as
`MoneyApi.reconciliationMismatches()`. Because `V010` rejects invalid postings at commit,
the only ways to see a mismatch are a disabled/dropped trigger, data restored from an
unprotected source, or a future schema bug. The check is therefore a cheap **canary**,
not the primary defence. A scheduled job that logs or alerts on non-empty results arrives
with the operations slice; today the integration tests assert the list is empty after
normal flows and after the concurrent cash race.

---

## 8. Proving it with property-based tests

### 8.1 Example tests vs properties

An example test states a fact about specific inputs:
`15.00 DEBIT / 15.00 CREDIT` is accepted. A property states a rule that must hold for
**all** inputs of a shape; the library generates hundreds or thousands of them, checks the
rule each time, and if one fails tries to **shrink** it (remove data, lower numbers) to a
minimal counterexample and prints the seed so you can reproduce it.

Step 3 used jqwik for state-machine command sequences. Step 5 uses it for arithmetic and
for the ledger balance invariant. jqwik is already in `pom.xml` from Step 3; its small
database of failing seeds is redirected into the Maven build directory
(`jqwik.database=${project.build.directory}/.jqwik-database`) so nothing leaks into the
repository.

### 8.2 jqwik vocabulary used here

| Annotation / API | Meaning |
|---|---|
| `@Property(tries = 10_000)` | run this method 10,000 times with freshly generated values |
| `@ForAll("madAmounts") Money a` | inject a value from the named `@Provide` generator |
| `@Provide` | method returning an `Arbitrary<T>` (a generator plus shrinking) |
| `Arbitraries.longs().between(-100_000_000L, 100_000_000L).map(cents -> new Money(BigDecimal.valueOf(cents, 2), CurrencyCode.MAD))` | whole-cent amounts mapped to valid `Money` values |
| `Arbitraries.of(CURRENCIES)` | pick uniformly from a fixed list |
| `Arbitraries.integers().between(0, 8).flatMap(size -> arbitraryLine().list().ofSize(size))` | generate a list whose size itself varies |
| `Arbitraries.integers().between(0, 10_000).map(n -> BigDecimal.valueOf(n, 4))` | rates `0.0000` … `1.0000` |

Because the generators produce only valid domain objects (whole cents, rates with four
decimals, positive line amounts), a failing property means a real rule bug, not a
generator producing invalid input.

### 8.3 The four properties of `LedgerBalancePropertyTest`

`money.LedgerBalancePropertyTest` is in package `com.laundry.money`, so it can use
`money.internal.domain` through the internal package rules that apply to tests. It
defines an **independent oracle** and checks four properties.

#### Property 1 — acceptance is exactly "single currency, at least two lines, zero sum" (10,000 tries)

```java
@Property(tries = 10_000)
void arbitraryLinesAreAcceptedExactlyWhenSingleCurrencyAndZeroSum(
    @ForAll("arbitraryLineLists") List<PostingLine> lines) {
  if (isBalancedSingleCurrency(lines)) {
    LedgerPosting posting = new LedgerPosting(UUID.randomUUID(), "property posting", lines);
    assertZeroSum(posting);
  } else {
    assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "property posting", lines))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
```

- The generator builds lists of size `0..8`; each line picks one of three accounts, one of
  `DEBIT`/`CREDIT`, one of `MAD`/`EUR`/`USD`, and an amount from 1 cent to `1,000,000`
  cents (`10,000.00`).
- `isBalancedSingleCurrency(lines)` is computed **independently** of `LedgerPosting`:
  it returns true only when there are at least two lines, all lines share one currency,
  and the per-currency signed sum (`DEBIT` as `+`, `CREDIT` as `-`) is exactly zero. This
  oracle uses a `HashMap<CurrencyCode, BigDecimal>` and simple `BigDecimal` arithmetic.
- If the oracle says balanced, constructing the posting must succeed and `assertZeroSum`
  recomputes the same facts from the created posting: at least two lines, one currency,
  every line positive, net zero, `debitTotal == creditTotal`, and per-currency net zero
  and one currency.
- If the oracle says not balanced (too few lines, mixed currencies, or non-zero net),
  construction must throw `IllegalArgumentException`.

This is the strongest statement: the constructor accepts **no more and no fewer** inputs
than the mathematical rule allows.

#### Property 2 — every same-currency list can be completed into an accepted zero-sum posting (10,000 tries)

```java
@Property(tries = 10_000)
void anySameCurrencyLinesCanBeCompletedIntoAZeroSumPosting(
    @ForAll("sameCurrencyLineLists") List<PostingLine> lines) {
  List<PostingLine> completed = withBalancingLine(lines);
  assertThat(completed.size()).isGreaterThanOrEqualTo(2);
  LedgerPosting posting = new LedgerPosting(UUID.randomUUID(), "completed posting", completed);
  assertZeroSum(posting);
}
```

- The generator picks one currency, then 1 to 8 lines in that currency with random
  directions and positive amounts.
- `withBalancingLine` sums debits and credits, computes the difference, and appends one
  line on the lighter side: a CREDIT of the difference when debits are heavier, or a
  DEBIT of the (negated) difference when credits are heavier. If the random lines
  already balance, they are returned unchanged.
- The completed list always has at least two lines (a single positive line can never
  balance, so it always gains a partner). Construction must accept it and the net must be
  zero.
- This shows the rule is not vacuously restrictive: valid postings exist in abundance,
  and any collection of same-currency lines can be made valid by adding the net amount on
  the missing side. It mirrors what `PostLedgerEntry` does when it builds a two-line
  commission posting.

#### Property 3 — moving one line by one cent breaks the balance (5,000 tries)

```java
@Property(tries = 5_000)
void perturbingOneLineByOneCentBreaksTheBalance(@ForAll("sameCurrencyLineLists") List<PostingLine> lines) {
  List<PostingLine> completed = withBalancingLine(lines);
  PostingLine first = completed.getFirst();
  PostingLine bumped = new PostingLine(first.accountCode(), first.direction(),
      first.amount().plus(Money.of("0.01", first.amount().currency())));
  List<PostingLine> unbalanced = new ArrayList<>(completed);
  unbalanced.set(0, bumped);

  assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "perturbed", unbalanced))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessageContaining("unbalanced");
}
```

Starting from any balanced posting, changing one line's amount by exactly one cent
(same currency, same direction) must make the constructor reject the posting as
unbalanced. There is no tolerance window and no rounding slack: the rule is exact to the
cent.

#### Property 4 — balanced lines in two currencies are still rejected (1,000 tries)

```java
@Property(tries = 1_000)
void mixedCurrencyPostingsAreRejectedEvenWhenEachCurrencyBalances(
    @ForAll("cents") long debitCents, @ForAll("cents") long creditCents) {
  Money mad = money(debitCents, CurrencyCode.MAD);
  Money eur = money(creditCents, CurrencyCode.EUR);
  List<PostingLine> lines = List.of(
      new PostingLine("provider_receivable", EntryDirection.DEBIT, mad),
      new PostingLine("platform_revenue", EntryDirection.CREDIT, mad),
      new PostingLine("provider_receivable", EntryDirection.DEBIT, eur),
      new PostingLine("platform_revenue", EntryDirection.CREDIT, eur));

  assertThatThrownBy(() -> new LedgerPosting(UUID.randomUUID(), "mixed", lines))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessageContaining("one currency");
}
```

Each currency balances internally (a MAD pair and a EUR pair), the global numeric debit
and credit totals are even equal in raw digits, and the posting is still rejected because
a posting must use **one** currency. This isolates the single-currency rule from the
arithmetic rule.

#### Why the four together matter

- Property 1 is an equivalence: accepted **iff** single-currency, at least two lines,
  zero-sum.
- Property 2 proves the accepted set is reachable and closed under "add the balancing
  line".
- Property 3 proves the boundary is sharp to one cent.
- Property 4 proves the currency rule is not accidentally satisfied by numeric balance.

Random testing is not a formal proof for every possible input, but with 26,000 ledger
cases plus the explicit example tests, the chance of a balancing bug surviving is
negligible — and the deferred database trigger repeats the same rule at commit for every
real posting. 26,000 ledger tries + 3,500 money tries = **29,500 new property cases**;
with Step 3's 52,000 the suite now runs **81,500 property cases**.

### 8.4 Running the property tests

```powershell
cd backend
.\mvnw.cmd -B test "-Dtest=LedgerBalancePropertyTest"
.\mvnw.cmd -B test "-Dtest=MoneyPropertyTest"
.\mvnw.cmd -B test "-Dtest=MoneyIntegrationTest"
```

Each property is reported as one JUnit test (`Tests run: 4` for
`LedgerBalancePropertyTest`); the `tries` count is internal to each property. jqwik calls
the property method once per generated sample and reports the number of tries in its own
listeners; failing seeds would be stored in the build directory's `.jqwik-database`.

---

## 9. Tests and verification

### 9.1 Test inventory

| Test class | Tests | Kind |
|---|---|---|
| `shared.CurrencyCodeTest` | 2 | JUnit examples |
| `shared.MoneyTest` | 7 | JUnit examples |
| `shared.MoneyPropertyTest` | 4 | jqwik, 3,500 tries |
| `money.CommissionTest` | 7 | JUnit examples |
| `money.LedgerPostingTest` | 8 | JUnit examples |
| `money.PaymentTest` | 4 | JUnit examples |
| `money.LedgerBalancePropertyTest` | 4 | jqwik, 26,000 tries |
| `money.internal.app.MoneyIntegrationTest` | 9 | `@SpringBootTest` + Testcontainers PostgreSQL |
| **Step 5 total** | **45** | 28 example + 8 property + 9 integration |
| Previous suite (Steps 1–4) | 73 | unchanged in count (SchemaIntegrationTest updated, same 7 tests) |
| **Full suite** | **118** | |

New test packages follow the module convention: module-level unit and property tests in
`com.laundry.<module>` (`com.laundry.money`, `com.laundry.shared`), integration tests in
`com.laundry.<module>.internal.app`.

### 9.2 Local verification

```powershell
cd backend
.\mvnw.cmd -B clean verify
```

Result of the final local verification run before committing Step 5:

```text
[INFO] Tests run: 118, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  01:35 min
```

`clean verify` also ran Maven Enforcer (Java 25, Maven 3.9.16+), Spotless (Google Java
Format), Error Prone with `-Xlint:all -Werror` on main and test code, `ModularityTest`
(3 tests), all Step 3 state-machine tests and properties, and all Testcontainers
integration tests against PostgreSQL 18 + PostGIS.

### 9.3 A note on `ModularityTest` and test classes

Before Step 5, every integration test lived inside its module's package, so Spring
Modulith's classpath scan could include test classes without complaints. Step 5's
`MoneyIntegrationTest` needs to drive a real order through `fulfilment` and then exercise
`money`; placing it in one module produced false "module depends on internal type of
another module" and cycle violations, and placing it in the root package turned
`root:com.laundry` into a slice that depends on modules which, through
`PostgresTestSupport`, depend back on the root slice.

The fix is principled: **module boundary rules are for production code** (`src/main/java`).
Tests are not modules; integration tests are allowed to cross modules to verify a
workflow. `ModularityTest` now passes a custom ArchUnit `ImportOption` that excludes
paths containing `/test-classes/`:

```java
private static final ImportOption EXCLUDE_TEST_CLASSES =
    location -> !location.asURI().toString().contains("/test-classes/");
private static final ApplicationModules MODULES =
    ApplicationModules.of(LaundryApplication.class, EXCLUDE_TEST_CLASSES);
```

The custom option is needed because ArchUnit's built-in `DoNotIncludeTests` only matches
`.../target/test-classes/...`, and this machine redirects the Maven build directory
outside OneDrive (see Step 2). The same exclusion works in Jenkins, where the build
directory is `target/`, and locally. The production module graph — 10 modules, public
packages only, no cycles — is still verified on every build; the boundary violations
that motivated the test (a module importing another module's `internal` package) are
still caught in main code.

### 9.4 Jenkins verification

After pushing `6ba6431` (`feat(money): add exact Money type, commission snapshots and
double-entry ledger`), the local Jenkins pipeline was triggered and **build #9** finished
**SUCCESS** on 2026-12-28 (03:07–03:10 UTC):

- **Maven stage (inside the Jenkins container):** checked out revision `6ba6431`, ran
  `./mvnw -B clean verify`, logged `Tests run: 118, Failures: 0, Errors: 0, Skipped: 0`
  and `BUILD SUCCESS` (Testcontainers integration tests included; Flyway validated 10
  migrations).
- **Docker image stage:** built `laundry-backend:build-9`.
- **Image smoke test:** started ephemeral `postgis/postgis:18-3.7` and
  `laundry-backend:build-9` on a per-build network; `GET /actuator/health` returned
  `{"groups":["liveness","readiness"],"status":"UP"}` about 13 seconds after the app
  container started (Flyway applied all 10 migrations to the empty smoke database).
- **Post actions:** removed the smoke containers and network; archived the jar and JUnit
  reports; total build duration 216,944 ms (about 3 min 37 s).

Link: <http://localhost:8081/job/laundry-platform/9/>.

---

## 10. Troubleshooting and pitfalls

| Symptom | Cause and fix |
|---|---|
| `IllegalArgumentException: Money has at most two decimal places` | An amount such as `"10.005"` reached `new Money(...)`/`Money.of(...)`. Amounts from input must have at most two decimals; computed values should use `Money.times(rate)` which rounds once. |
| `IllegalArgumentException: Cannot combine MAD and EUR without a conversion rate` | Two `Money` values of different currencies were added, subtracted or compared. Convert explicitly (not implemented) or fix the data; never cast or convert silently. |
| `BigDecimal` equality surprising (`10.0` vs `10.00`) | Use `compareTo(...) == 0` when comparing raw scale-bearing `BigDecimal` rates (as the code does for `commissionRate`), or wrap amounts in `Money` whose scale is normalised to 2. |
| A 0.00 commission produced no ledger posting | Expected: `PostingLine` requires a positive amount. The payment and `PAID` status are recorded; `PaymentReceipt.ledgerPostingId()` is empty. Reconciliation still passes. |
| `Unknown ledger account: ...` | `PostingRequest.Line.accountCode` does not exist in `money_ledger_accounts`. Only the seeded codes (`provider_receivable`, `platform_revenue`) exist now; new accounts need a migration. |
| Raw SQL ledger insert fails at `commit()` with SQLSTATE `23514` | The `V010` deferred trigger rejected an unbalanced or mixed-currency posting. Insert all lines of a posting in one transaction, all in one currency with equal debit/credit totals. This is the guard working, not a bug. |
| `SchemaIntegrationTest` old single-line ledger insert fails | Same reason: the guard now applies. Insert a balanced pair (see `insertBalancedLedgerPosting`). |
| `UPDATE`/`DELETE` on snapshots fails with SQLSTATE `23514` | `money_order_commission_snapshots_append_only` trigger: snapshots are immutable by design. Correct the policy version by inserting a new order/policy row, never edit the snapshot. |
| Second `recordCash` call throws `IllegalTransitionException` instead of returning the old receipt | By design: recording cash is a command, not an upsert. The second call finds the order already `PAID`; the first receipt is the truth. HTTP idempotency keys arrive in Step 6. |
| `DataIntegrityViolationException` on `money_payments` or `money_ledger_entries` unique constraints | A code path bypassed the order lock/state machine; the unique constraints are the last line of defence. Check that the service runs inside `@Transactional`. |
| Test class annotated `@Transactional` makes concurrency test always pass | Never annotate the test class: each thread must call the service and commit its own transaction to exercise the `SELECT ... FOR UPDATE` lock and the deferred trigger. |
| Hard-coded policy version 2 test fails randomly | The Testcontainers database is shared across test classes. Read `findCurrentPolicy()` and use `version + 1` when inserting a new policy, and use fresh UUIDs for every order. |
| `ModularityTest` fails with violations mentioning test classes | Ensure the custom `EXCLUDE_TEST_CLASSES` option is passed; `ApplicationModules.of(LaundryApplication.class)` alone scans the test classpath too. |
| Flyway reports checksum mismatch for `V007` | An applied migration was edited. Restore it and add a new forward migration (`V011__...sql`); never edit applied files. Existing developer databases apply `V010` automatically at next startup. |
| `MoneyIntegrationTest` fails with Docker connection error | Docker Desktop is not running or Testcontainers cannot reach it; start Docker and rerun. |

---

## 11. Exercises

1. **Post a manual multi-line entry.** Call `MoneyApi.post` with two DEBIT lines
   (`provider_receivable` 7.00 and 3.00) and one CREDIT line (`platform_revenue` 10.00).
   Then query `money_ledger_entries` by posting id and verify 3 rows, same `posting_id`,
   same currency, debit total 10.00 = credit total 10.00. Try changing one line to 9.99
   and describe which layer rejects it before any SQL runs.
2. **Add two money properties.** In `MoneyPropertyTest`, add properties for
   `a.negated().negated().equals(a)` and `a.plus(b).minus(b).equals(a)` with negative
   amounts included. Then write one for `times(BigDecimal.ZERO)` being `Money.zero`.
3. **Probe rounding at the half-cent edges.** With policy version 1 (10 %), create
   payable orders priced `0.04`, `0.05`, `100.04` and `100.05` MAD. Record cash on each
   and write down the commission snapshot and ledger amount you expect by hand before
   running the test. Check `0.04 → 0.00` (no posting), `0.05 → 0.01`, `100.04 → 10.00`,
   `100.05 → 10.01`.
4. **Publish policy version 3.** Insert a policy at `0.1250`, create an order with that
   version and rate, pay it, and verify the old version-1 order still has a 10 % snapshot
   and 15.00 posting. Check that `commissionFor` on the old order returns version 1.
5. **Attack the trigger from `psql`.** Insert a DEBIT line of 10.00 MAD and a CREDIT
   line of 10.00 EUR with the same `posting_id`, in one transaction, and COMMIT. Read the
   error message and SQLSTATE; explain which `IF` branch fired. Then insert a balanced
   pair, commit, and verify the rows are visible.
6. **Design a refund posting.** If a dispute is fully refunded online in the future, the
   platform would reverse the commission: which account gets DEBIT and which gets CREDIT
   to reduce both `provider_receivable` and `platform_revenue`? Why must this be a new
   posting rather than an edit or delete of the original lines? Check `PostingLine` and
   the append-only trigger against your answer.
7. **When is the reconciliation canary useful?** With `V010` active,
   `findUnbalancedPostingIds()` can never return a row. List situations where it could
   still catch a problem (trigger disabled during maintenance, restored dump from a
   system without the trigger, migration bug) and what a scheduled job should do when the
   list is non-empty.
8. **Explain the lock in your own words.** In `concurrentCashRecordingsCreateExactlyOnePaymentAndOnePosting`,
   trace what the second transaction does while the first is inside `recordCash`. Which
   SQL statement makes it wait? What does it see after the first commits, and which exact
   check throws?

---

## 12. Glossary

| Term | Meaning |
|---|---|
| **`Money`** | Immutable value object: a `BigDecimal` amount at scale 2 with a `CurrencyCode`; refuses mixed-currency arithmetic. |
| **Value object** | Object defined only by its value (no identity), immutable, validated at construction; Java `record` is a natural fit. |
| **Compact constructor** | Constructor body in a record without a parameter list; used to validate/normalise components before assignment. |
| **`BigDecimal`** | Java arbitrary-precision decimal number; exact decimal arithmetic, explicit rounding. |
| **Scale** | Number of digits after the decimal point in a `BigDecimal` (`150.00` has scale 2). |
| **`RoundingMode.HALF_UP`** | Rounds to nearest, halves away from zero (`10.005 → 10.01`, `-10.005 → -10.01`); used for commissions. |
| **`CurrencyCode`** | Three-uppercase-letter currency identifier (`MAD`, `EUR`, `USD`), no conversion. |
| **Double-entry bookkeeping** | Accounting method where every event is a posting with equal total debits and credits across at least two accounts. |
| **Account** | A named bucket in the chart of accounts; has a kind (`ASSET`, `LIABILITY`, `REVENUE`, `EXPENSE`, `EQUITY`). |
| **Debit / Credit** | The two sides of an account line; debits increase assets/expenses, credits increase liabilities/revenue/equity. |
| **Posting / journal entry** | A group of lines sharing one `posting_id`, one currency, balanced debit and credit totals. |
| **Line** | One account + direction + positive amount inside a posting. |
| **Ledger** | The append-only collection of all journal lines; account balances are sums over lines. |
| **Receivable** | Asset: money owed to the business. `provider_receivable` is commission owed by providers for cash orders. |
| **Revenue** | Income earned; `platform_revenue` is commission earned by the platform. |
| **Cash-first** | Launch model: customer pays provider in cash; provider keeps cash minus commission and owes the platform the commission. |
| **Commission policy** | Versioned rate (`numeric(5,4)` in [0,1]) in `money_commission_policies`; version 1 = 10 %. |
| **Commission snapshot** | Immutable copy of policy version, rate, base and amount stored per order at creation; later policy changes never touch it. |
| **Domain event** | Public immutable fact record (`OrderCreated`) published by one module for others to react to without importing the publisher's internals. |
| **`@EventListener`** | Spring annotation marking a method called synchronously when a matching event is published in the `ApplicationEventPublisher`. |
| **Transaction propagation (`REQUIRED`)** | Spring default: a `@Transactional` method joins an existing transaction instead of opening a second one; all work commits or rolls back together. |
| **Pessimistic lock (`SELECT ... FOR UPDATE`)** | Locks the selected row until transaction end; concurrent writers wait. Used on the order when cash is recorded. |
| **Optimistic lock (`version`)** | `UPDATE ... WHERE id = ? AND version = ?`; if 0 rows updated, someone else changed the row first. |
| **Deferred constraint trigger** | PostgreSQL trigger declared `DEFERRABLE INITIALLY DEFERRED`; fires at `COMMIT`, allowing multi-statement invariants like a complete posting. |
| **`ON CONFLICT ... DO NOTHING`** | PostgreSQL insert that silently skips when a unique constraint would be violated; used for idempotent snapshot insertion. |
| **SQLSTATE `23514`** | `check_violation`, used by our trigger functions for domain guard failures; `23505` = unique violation. |
| **Reconciliation canary** | Cheap read-only check for impossible ledger states; expected empty, alerts if not. |
| **Idempotent** | Safe to repeat without changing the result; here the snapshot insert is idempotent, while `recordCash` is deliberately command-like (a repeat fails). |
| **Clock bean** | Injected `java.time.Clock` (`Clock.systemUTC()` in production) so time is explicit and testable. |
| **jqwik** | Property-based testing library for JUnit 5; generates inputs, shrinks failures, reruns seeds. |
| **Property** | Rule asserted for all generated inputs (`@Property`), as opposed to one example (`@Test`). |
| **Arbitrary / `@Provide`** | jqwik generator (`Arbitrary<T>`) supplied by a `@Provide` method and injected with `@ForAll`. |
| **Shrinking** | When a property fails, jqwik searches for a smaller input that still fails, e.g. a shorter list or smaller amount. |
| **Oracle** | Independent implementation of the expected rule used to check the code under test (`isBalancedSingleCurrency` in the property test). |

---

## 13. What comes next

**Step 6 - Identity, audit, event publication and idempotency.** The next Phase 1 slice
adds OTP login challenges, server-side sessions, roles and ownership checks with Spring
Security; append-only audit events; the Spring Modulith event publication registry on
top of the plain `OrderCreated` event so module reactions are durable beyond the
transaction; and the `Idempotency-Key` filter for HTTP commands.

Later Phase 2 brings the first vertical trust-flow slice (booking → order → custody →
dual confirmation → lock), the OpenAPI contract and the Next.js web app, where the
money API will get HTTP controllers. Still deliberately deferred from this step:
online payments and refunds (`PaymentGateway`, `money_refunds`), provider earnings and
`holdPayout()`, a scheduled reconciliation job with alerting, and account-balance
reporting views.

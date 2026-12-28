# Step 4 - Database foundation: PostgreSQL, Flyway, JDBC and Testcontainers

## 1. Why this step exists

After Step 3 the business rules lived in pure Java state machines. They could tell us
what a valid order, quotation or inventory revision is, but nothing survived a restart:
there were no tables, no migrations and no database. Step 4 gives the domain a durable
home and, more importantly, makes the critical safety rules **enforceable by PostgreSQL
itself**.

The plan for this step (Phase 1, first slice) asks for:

1. PostgreSQL 18 + PostGIS, with baseline migrations that cover **every table** missing
   from section 3 of the plan (not only the ones used today).
2. Persistence for the aggregates modelled in Step 3: requests, quotations, orders,
   transport legs, custody records and inventory revisions.
3. Database-enforced invariants: state and cross-field `CHECK`s, the partial unique
   index for one `SENT` quotation per request, row locks, optimistic versions, append-only
   history, and triggers that make a locked inventory revision immutable.
4. Integration tests against a real PostgreSQL + PostGIS database — no in-memory fake.

This is a "trust-first" product. A customer hands over clothes and trusts that the
inventory they confirmed cannot be rewritten later. That promise is too important to
live only in application code: the database repeats the most important rules so a bug,
an admin script or a rushed SQL statement cannot silently break them.

---

## 2. What was built at a glance

| Area | Files / result |
|---|---|
| Dependencies | `spring-boot-starter-jdbc` (HikariCP, Spring JDBC, transactions), `spring-boot-starter-flyway`, `flyway-database-postgresql`, PostgreSQL driver at runtime; test scope: `spring-boot-testcontainers`, `testcontainers-postgresql`, `testcontainers-junit-jupiter` |
| Configuration | `backend/src/main/resources/application.yml`: datasource URL/user/password from environment variables, Flyway enabled on `classpath:db/migration` |
| Migrations | 9 files `V001` … `V009` in `backend/src/main/resources/db/migration/` |
| Schema | **48 module tables** + PostGIS `spatial_ref_sys` + Flyway history; all module tables prefixed by owner |
| Seed data | 6 policy values, 10 % commission policy, 2 ledger accounts, 7 garment categories, 4 service types |
| Booking persistence | `booking.internal.persistence` (`RequestRepository`, `QuotationRepository`, records) and `booking.internal.app.BookingService` |
| Fulfilment persistence | `fulfilment.internal.persistence` (`OrderRepository`, `TransportLegRepository`, records) and `fulfilment.internal.app.OrderService` |
| Custody persistence | `custody.internal.persistence.CustodyRepository`, `custody.internal.app.CustodyService`, `custody.internal.domain.Party` |
| Shared error | `com.laundry.shared.ConcurrentUpdateException` |
| Integration tests | `PostgresTestSupport`, `SchemaIntegrationTest` (7 tests), `BookingIntegrationTest` (4), `OrderIntegrationTest` (6), `CustodyIntegrationTest` (5) = **22 new tests**; full suite = **73 tests** |
| Pipeline | `Jenkinsfile` smoke stage now starts an ephemeral PostGIS container beside the app image; `infra/jenkins/compose.yaml` adds `host.docker.internal` for Testcontainers inside Jenkins |
| Documentation | this guide, [`docs/data-model.md`](../data-model.md), ADR [016](../adr/016-sql-first-persistence-and-testcontainers.md) and [017](../adr/017-module-owned-tables-and-database-invariants.md) |

The Step 3 pure state machines were not modified. They remain free of Spring, JDBC,
clocks and random sources.

---

## 3. How a Spring Boot application talks to PostgreSQL

### 3.1 The dependency chain

Adding `spring-boot-starter-jdbc` pulls in three important things:

- **Spring JDBC** (`JdbcTemplate`, `JdbcClient`, exception translation). It is a thin,
  explicit layer over plain JDBC; we write the SQL ourselves.
- **HikariCP**, a connection pool. Opening a PostgreSQL connection is expensive (TCP
  handshake, authentication, process start on the server). A pool keeps a few
  connections open and lends them to code for the duration of a transaction.
- **Spring's transaction support** (`@Transactional`), which opens a connection, begins
  a transaction, commits on success or rolls back on a runtime exception, then returns
  the connection to the pool.

The **PostgreSQL JDBC driver** (`org.postgresql:postgresql`) is the only piece that
knows the PostgreSQL wire protocol. It is declared with `<scope>runtime</scope>` because
our code only talks to standard `javax.sql.DataSource` / `JdbcClient` APIs, never to
PostgreSQL-specific driver classes. At runtime it is loaded automatically when the
datasource connects.

Flyway needs two artifacts: `spring-boot-starter-flyway` integrates migration at startup,
and `flyway-database-postgresql` teaches Flyway the PostgreSQL specifics it needs in
Flyway 12.

```
Spring service (@Transactional)
   │  calls
Repository (@Repository)  ──>  JdbcClient  ──>  DataSource (HikariCP)  ──>  PostgreSQL driver
   │                                                                          │
   └── SQL, named parameters, RowMapper                                       ▼
                                                                    PostgreSQL 18 + PostGIS
```

### 3.2 `JdbcClient`: SQL you can read

`JdbcClient` is the modern facade introduced in Spring Framework 6.1. It wraps
`JdbcTemplate`, makes named parameters (`:customerId`) readable, and still returns
translated exceptions. A typical repository method from
`OrderRepository`:

```java
@Transactional
public OrderRecord create(NewOrder newOrder) {
  return jdbc.sql(
          "INSERT INTO fulfilment_orders"
              + " (request_id, quotation_id, customer_id, provider_id, currency, quoted_amount,"
              + "  commission_rate)"
              + " VALUES (:requestId, :quotationId, :customerId, :providerId, :currency,"
              + "         :quotedAmount, :commissionRate)"
              + " RETURNING " + COLUMNS)
      .param("requestId", newOrder.requestId())
      .param("quotationId", newOrder.quotationId())
      .param("customerId", newOrder.customerId())
      .param("providerId", newOrder.providerId())
      .param("currency", newOrder.currency())
      .param("quotedAmount", newOrder.quotedAmount())
      .param("commissionRate", newOrder.commissionRate())
      .query(ROW_MAPPER)
      .single();
}
```

Things to notice:

- **Named parameters** (`:requestId`) are bound by the driver, so values can never be
  interpreted as SQL — this is how we prevent SQL injection. Never build SQL by
  concatenating user input.
- **`RETURNING`** is a PostgreSQL feature: one statement inserts a row and returns the
  generated defaults (`id` from `uuidv7()`, `state`, `version`, timestamps). No second
  `SELECT` needed.
- **`.single()`** expects exactly one row and throws otherwise; `.optional()` returns
  `Optional`; `.update()` returns the number of affected rows.
- **`RowMapper`** is a small lambda that turns a `ResultSet` row into a Java record:

```java
private static final RowMapper<OrderRecord> ROW_MAPPER =
    (rs, rowNum) ->
        new OrderRecord(
            rs.getObject("id", UUID.class),
            new LaundryOrder(
                OrderState.valueOf(rs.getString("state")),
                Hold.valueOf(rs.getString("hold")),
                PaymentStatus.valueOf(rs.getString("payment_status")),
                rs.getInt("processing_step")),
            rs.getLong("version"));
```

Mapping is explicit: the string `state` becomes the `OrderState` enum, the four
columns become the pure `LaundryOrder` record, and `version` stays beside it.

### 3.3 Configuration and environment

`application.yml` contains only local defaults that match `infra/compose.yaml` and
`.env.example`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${POSTGRES_PORT:5433}/${POSTGRES_DB:laundry}
    username: ${POSTGRES_USER:laundry}
    password: ${POSTGRES_PASSWORD:change-me-local}
    hikari:
      maximum-pool-size: 10
      minimum-idle: 2
  flyway:
    enabled: true
    locations: classpath:db/migration
    validate-on-migrate: true
```

- `${NAME:default}` is Spring's placeholder syntax: read environment variable `NAME`,
  otherwise use the default.
- The local port is **5433** on purpose; `infra/compose.yaml` maps container port 5432 to
  `127.0.0.1:5433` so a developer's native PostgreSQL on 5432 does not clash.
- Inside a Docker network (Jenkins smoke test) the app talks directly to the database
  container on port **5432**, so the smoke stage sets `POSTGRES_PORT=5432`.
- Standard Spring environment variables such as `SPRING_DATASOURCE_URL` also work and
  override everything if needed in staging/production.
- `change-me-local` is a local placeholder, not a secret; real environments inject
  credentials and nothing sensitive is committed.

**Health endpoint.** Actuator now sees the `DataSource` and includes a database health
indicator. `/actuator/health` returns `UP` only when the application can obtain a
database connection. Because `show-details: never` is configured, details are not exposed
to untrusted clients. This is why the existing smoke test automatically became a
database connectivity test too.

### 3.4 Transactions: who owns them?

A transaction groups SQL statements into one all-or-nothing unit. In this project the
rule is simple:

- **Repositories** only load/save rows with SQL. They do not decide business rules.
- **Application services** in `internal.app` own the transaction boundary with
  `@Transactional`. A transition is: lock the row (`SELECT ... FOR UPDATE`), ask the pure
  state machine for the next state, save the row.

Spring implements `@Transactional` with a proxy: callers call the proxy, the proxy opens
a transaction, invokes the real method and commits or rolls back. Two consequences to
remember:

1. **Runtime exceptions roll back.** `IllegalTransitionException`,
   `ConcurrentUpdateException` and Spring's `DataAccessException` are runtime exceptions,
   so the transaction rolls back. The `IllegalTransitionException` is thrown *before*
   any SQL update, so nothing was changed anyway.
2. **Self-invocation does not go through the proxy.** Calling a `@Transactional` method
   on `this` inside the same bean bypasses the transaction interceptor. Our services call
   repository beans, and callers call service beans through their proxies; keep
   transactional methods public and call them from another bean.

Inside a service method, nested `@Transactional` repository calls simply join the
existing transaction (propagation `REQUIRED`).

---

## 4. PostgreSQL 18 + PostGIS in Docker

### 4.1 Why PostgreSQL and PostGIS?

The plan chose PostgreSQL 18 because it gives us:

- **JSONB** for immutable snapshots (pricing, addresses, policy values) that can still
  be queried.
- **Partial unique indexes** (`... WHERE state = 'SENT'`) — exactly the "at most one
  active row" rules we need.
- **`CHECK` constraints and triggers** — the second line of defence for custody and
  money.
- **`uuidv7()` built in** since PostgreSQL 18: time-ordered UUIDs generated by the
  database as defaults.
- **`numeric`** exact arithmetic for money (no floating-point rounding mistakes).
- **`timestamptz`** for timezone-aware instants.

**PostGIS** adds geospatial types. The schema uses `geography(Point, 4326)` on
`identity_addresses.location` and `provider_profiles.location` with GiST indexes so
"providers near this address" can be answered efficiently. Even though nearby-search is
not wired yet, storing addresses/profiles with coordinates from the start avoids a
painful migration later. PostGIS is available in the same `postgis/postgis:18-3.7`
image, so there is no extra service.

### 4.2 The local container

`infra/compose.yaml` runs the same image used by tests:

- container port `5432`, published on host `127.0.0.1:5433`
- database `laundry`, user `laundry`, local password from `.env`
- persistent volume `postgres-data`
- health check `pg_isready`

We verified the running container:

```
PostgreSQL 18.7
postgis_lib_version() = 3.7.0
uuidv7() works
```

> **Host vs container port.** From Windows you connect to `localhost:5433`; from another
> container on the same Docker network you connect to `postgres:5432`. Both are correct;
> they describe different places.

### 4.3 Data types chosen on purpose

| Concern | Choice | Why |
|---|---|---|
| Identifier | `uuid PRIMARY KEY DEFAULT uuidv7()` | Globally unique, safe to expose, non-guessable, time-ordered so B-tree inserts append instead of jumping around |
| Time | `timestamptz` | Stores an instant in UTC, converts per session; the app converts to `Instant` |
| Money | `numeric(12,2)` + `char(3)` currency check | Exact decimal arithmetic; every amount carries its currency; check `^[A-Z]{3}$` |
| Quantity | `numeric(10,3)` | Supports piece counts and kilogram weights (0.5 kg) |
| State | `text` + named `CHECK` | Readable in SQL and logs, while the database rejects typos or values unknown to the state catalogue |
| Snapshot | `jsonb` | Frozen copy of prices, addresses, policy or clause at the time of agreement |
| Optimistic lock | `bigint` `version` | Cheap concurrency check on mutable aggregates |
| Ownership | `uuid` without foreign key across modules | Keeps module tables decoupled (see section 6) |

---

## 5. Flyway: versioned database migrations

### 5.1 What Flyway does

Flyway is a migration tool. It scans `classpath:db/migration` for files named
`V<version>__<description>.sql`, sorts them by version, and applies any file that is
not yet recorded in the `flyway_schema_history` table. Each applied file gets a
**checksum**; on the next startup Flyway validates that the file on disk still matches
the checksum recorded when it ran.

At application startup Spring Boot's Flyway auto-configuration runs migrations
**before** the application is ready to serve requests. In tests, the same Flyway API is
called in `PostgresTestSupport` before the Spring context starts.

### 5.2 Our one migration stream

| File | Contents |
|---|---|
| `V001__extensions_and_shared.sql` | `CREATE EXTENSION IF NOT EXISTS postgis`, shared tables, seed policies, append-only trigger function |
| `V002__identity.sql` | users, roles (including 4 admin subroles), addresses, OTP challenges, sessions |
| `V003__provider.sql` | garment categories, service types, profiles, verifications, offerings, pricing rules, working hours, responsibility clauses |
| `V004__booking.sql` | requests (+items, photos), versioned quotations (+items) |
| `V005__fulfilment.sql` | orders, transport legs, processing steps, incidents |
| `V006__custody_and_immutability.sql` | custody records, revisions, items, confirmations, evidence, return inspections, **trigger functions and triggers** |
| `V007__money.sql` | commission policies/snapshots, payments, refunds, ledger accounts/entries, earnings |
| `V008__resolution.sql` | disputes/events, compensations, reviews |
| `V009__notification_and_audit.sql` | notifications, chat threads/messages, audit events |

Rules we follow:

1. **Never edit an applied migration.** Flyway will refuse to start on checksum
   mismatch. To change the schema later, add `V010__...sql` (or higher).
2. **One concern stream is fine in a modular monolith.** We use a single Flyway history
   because it is one deployable and one schema; table names carry module ownership.
3. **SQL is reviewed like Java code.** Constraints and indexes are part of the design, not
   invisible ORM output.
4. **Local reset is disposable.** `docker compose -f infra/compose.yaml down -v` removes
   the volume; the next startup replays `V001`…`V009` on an empty database.

### 5.3 Seeing it work

Running the app locally (`spring-boot:run` or the jar) from a checkout with the Compose
stack up produced:

```
Migrating schema "public" to version "001 - extensions and shared"
...
Migrating schema "public" to version "009 - notification and audit"
Successfully applied 9 migrations to schema "public", now at version v009 (execution time 00:00.678s)
Tomcat started on port 18080 (http)
Started LaundryApplication
```

and `GET /actuator/health` returned:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

The local database afterwards contained 50 base tables: 48 module tables +
`spatial_ref_sys` (PostGIS) + `flyway_schema_history` (Flyway).

A harmless warning appears on the PostGIS image because the `postgis` extension is
already installed by the image entrypoint:

```
DB: extension "postgis" already exists, skipping (SQL State: 42710)
```

`CREATE EXTENSION IF NOT EXISTS` is still the right statement: on a plain PostgreSQL
image it installs the extension, on the PostGIS image it is a no-op.

### 5.4 Why not Hibernate / `ddl-auto`?

JPA/Hibernate would generate tables from entity classes. That hides the schema, makes
partial indexes, triggers and PostGIS columns awkward, encourages mutable entity models
instead of the pure records from Step 3, and can silently alter the schema. Explicit SQL
plus Flyway is the better fit for a system whose selling point is enforced custody and
money invariants. ADR 016 records the full reasoning, including alternatives such as
jOOQ.

---

## 6. Tour of the schema

[`docs/data-model.md`](../data-model.md) lists all 48 tables. Here are the decisions
worth understanding, module by module.

### 6.1 Module prefixes and no cross-module foreign keys

Every table starts with its owner module's prefix: `booking_requests`,
`fulfilment_orders`, `custody_revisions`, `money_ledger_entries`, `audit_events`, …
Inside one module, foreign keys enforce relationships:

- `booking_quotation_items.quotation_id` → `booking_quotations.id`
- `custody_revision_items.revision_id` → `custody_revisions.id`
- `money_order_commission_snapshots.commission_policy_id` → `money_commission_policies.id`

Between modules we store plain UUIDs: `custody_records.order_id` is an order owned by
`fulfilment`; `fulfilment_orders.customer_id` is a user owned by `identity`. A database
foreign key would couple module lifecycles and schema migrations; the modular monolith
already forbids reaching into another module's code. This mirrors the rule "a module
never reads another module's tables".

### 6.2 Booking: request vs quotation versions

A **request** describes what the customer wants (items, photos, transport mode, preferred
slot). A **quotation** is one priced offer version for that request. A request can have
many quotation rows (`version_number` 1, 2, 3…), but **at most one may be `SENT`** at a
time. Changing a price creates a new version; the previous one becomes `SUPERSEDED`.

Prices are snapshotted into `booking_quotation_items` (`unit_price`, `line_total`,
`pricing_rule_version`) and catalogue entries are copied as codes (garment category code
and service type code) rather than foreign keys into `provider_*` tables. Later price or
catalogue changes cannot rewrite what the customer was offered. The full quotation also
stores `pricing_snapshot`, `service_address_snapshot` and an optional policy version.

Garment categories and service types are **two separate tables** (`provider_garment_categories`
vs `provider_service_types`): "shirt" is a garment, "dry cleaning" is a service.
Conflating them into one lookup table was a problem in earlier drafts of the plan.

### 6.3 Fulfilment: the four facts of an order

`fulfilment_orders` has four independent columns matching `LaundryOrder`:

- `state` — the 12 canonical order states
- `hold` — `NONE`, `DISPUTE`, or `ADMIN`
- `payment_status` — `UNPAID` or `PAID`
- `processing_step` — how many processing steps are done

Plus identity and agreement data (`request_id`, `quotation_id`, `currency`,
`quoted_amount`, `commission_rate`, `commission_policy_version`, address snapshot),
`completed_at`, and optimistic `version`. Keeping the four facts as four columns (not one
merged status) means a hold does not overwrite state, recording cash does not move the
order, and processing progress does not change state. Transport legs live in their own
table with their own vacuum state machine and at most one `PICKUP` and one `DELIVERY`
leg per order.

The database repeats the pure aggregate's invariants with `CHECK` constraints (section
7.1).

### 6.4 Custody: stable garment references and immutable revisions

`custody_records` opens at collection: bag seal, declared piece count, responsibility
clause version and snapshot. Under it, `custody_revisions` are numbered 1, 2, 3…
(`OPEN` → half-confirmed → `LOCKED`, or `SUPERSEDED` by a correction).

`custody_revision_items.garment_ref` is the **stable identity of a physical garment
across revisions**. When a correction adds a missed shirt, the new revision keeps the
same `garment_ref` for the already-known items; that is how history stays comparable to
the final locked inventory. Items also snapshots category code, service type code,
condition (`GOOD`, `WORN`, `STAINED`, `TORN`, `DAMAGED`, `MISSING`) and price.

`custody_confirmations` stores one row per party per revision (`CUSTOMER` or `PROVIDER`,
unique `(revision_id, party)`). Two distinct parties locking a revision is the heart of
the trust model. Confirmations and evidence are append-only.

### 6.5 Money: snapshots and a cash-first ledger

The commission rate is versioned in `money_commission_policies` (version 1 = 0.1000,
i.e. 10 %) and **snapshotted onto each order** in `money_order_commission_snapshots` and
on `fulfilment_orders` columns, so a future rate change never rewrites old orders.

At launch customers pay cash to the provider at handover. The provider therefore holds
the cash; the platform does **not** book provider earnings at the moment of payment.
Instead the ledger books a commission receivable:

- `provider_receivable` — asset, what the provider owes the platform
- `platform_revenue` — revenue, the commission earned

`money_ledger_entries` holds DEBIT/CREDIT lines sharing a `posting_id`; the table is
append-only by trigger. The Java `Money` value type, the posting service that guarantees
each posting sums to zero, and its property test arrive in Step 5; Step 4 lays down the
store and its guard rails.

### 6.6 Identity, provider, resolution, notification, audit, shared

- Identity: one account can hold several roles; admins have one of four subroles
  (`ADMIN_VERIFIER`, `ADMIN_SUPPORT`, `ADMIN_FINANCE`, `ADMIN_SUPER_ADMIN`). OTP
  challenges and sessions store only hashes. At most one default address per user.
- Provider: verification documents carry a SHA-256; a provider can only be `is_listable`
  while `VERIFIED`; offerings are unique per provider × garment category × service type.
- Resolution: a dispute has a response deadline after it was opened; at most one active
  dispute per order; a review has rating 1–5 and at most one provider reply (text and
  timestamp must be both set or both null).
- Notification/audit: notification messages, one chat thread per order and messages;
  `audit_events` is append-only.
- Shared: versioned policy values, feature flags, transactional outbox and idempotency
  keys — the infrastructure every module will use for notifications, refunds and safe
  retries.

---

## 7. Database-enforced invariants

The pure state machines prevent illegal transitions in Java. PostgreSQL gives us a
second layer. There are three tools: `CHECK` constraints, partial unique indexes, and
triggers.

### 7.1 `CHECK` constraints

A `CHECK` is a boolean expression evaluated on every insert/update. If it is false (or
null — use `IS NULL OR ...` carefully), PostgreSQL rejects the row with SQLSTATE `23514`.
For `fulfilment_orders`:

```sql
CONSTRAINT fulfilment_orders_completed_paid_check CHECK
    (state <> 'COMPLETED' OR payment_status = 'PAID'),
CONSTRAINT fulfilment_orders_paid_state_check CHECK (payment_status <> 'PAID' OR state IN
    ('READY_FOR_RETURN', 'DELIVERED_PENDING', 'DELIVERY_UNCONFIRMED', 'COMPLETED')),
CONSTRAINT fulfilment_orders_step_state_check CHECK (processing_step = 0 OR state IN
    ('IN_PROCESSING', 'READY_FOR_RETURN', 'DELIVERED_PENDING', 'DELIVERY_UNCONFIRMED', 'COMPLETED'))
```

The integration test proves that even bypassing Java and issuing raw `UPDATE` statements
cannot set `COMPLETED` on an unpaid order, mark an `AWAITING_COLLECTION` order as paid,
set a non-zero processing step too early, or give a commission rate above 1. Spring
translates the `PSQLException` (SQLSTATE 23514) into
`DataIntegrityViolationException`.

`CHECK` constraints are also used for vocabularies (`state IN (...)`) and smaller rules:
slots must end after they start, amounts must be positive, currencies must match
`^[A-Z]{3}$`, a provider cannot be listable unless verified, a review reply text and
timestamp are set together, and so on.

### 7.2 Partial unique index: at most one `SENT` quotation per request

A normal unique index on `booking_quotations(request_id)` would allow only one quotation
ever, which is wrong: we need price-version history. A *partial* unique index applies
only to rows matching a condition:

```sql
CREATE UNIQUE INDEX booking_quotations_one_sent_per_request
    ON booking_quotations (request_id)
    WHERE state = 'SENT';
```

Now a request may have any number of `SUPERSEDED`, `EXPIRED`, `REJECTED` or `ACCEPTED`
quotations, but only **one `SENT`** at a time. If two concurrent transactions try to
send two quotes for the same request, PostgreSQL rejects one with SQLSTATE `23505`
(unique violation). The intended workflow is transactional:

1. Supersede the previous version (`UPDATE ... SET state = 'SUPERSEDED'`).
2. Insert the new version in `SENT` in the same transaction.

`BookingIntegrationTest.atMostOneQuotationPerRequestMayBeSent` proves both halves:
creating a second `SENT` quote directly fails, and superseding the first then creating
version 2 succeeds, leaving exactly one `SENT` row. Accepting a quotation also records
`accepted_at` in the same update.

The same pattern protects other "one active row" rules:

- `custody_revisions_one_active_per_record` — only one revision per custody record in an
  active confirmation state;
- `identity_addresses_one_default_per_user`;
- `resolution_disputes_one_active_per_order`;
- `identity_users_phone_unique` / `identity_users_email_unique` (case-insensitive email).

### 7.3 Append-only history: `shared_reject_append_only_mutation()`

Some tables are historical facts: an audit event that happened, a ledger line that was
posted, a party's confirmation. Correcting history means adding a new fact (new revision,
new compensating posting), never editing or deleting the old one. A single trigger
function guards all of them:

```sql
CREATE FUNCTION shared_reject_append_only_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '%.% rows are append-only and cannot be %',
        TG_TABLE_SCHEMA, TG_TABLE_NAME, lower(TG_OP)
        USING ERRCODE = '23514';
END;
$$;
```

Line by line:

- `RETURNS trigger` and `LANGUAGE plpgsql` — a trigger function is called by PostgreSQL
  for each row and uses the PL/pgSQL procedural language.
- `TG_TABLE_SCHEMA`, `TG_TABLE_NAME`, `TG_OP` are automatic trigger variables (operation
  is `INSERT`, `UPDATE`, `DELETE`). They let one function serve several tables and report
  a precise message.
- `RAISE EXCEPTION ... USING ERRCODE = '23514'` aborts the statement and makes it look
  like a check-constraint violation to JDBC clients.

The trigger is attached with:

```sql
CREATE TRIGGER audit_events_append_only
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION shared_reject_append_only_mutation();
```

`BEFORE UPDATE OR DELETE` means the function runs before the row is changed; since it
always raises, the row is never touched. It is attached to `audit_events`,
`money_ledger_entries`, `custody_confirmations`, `custody_evidence` and
`resolution_dispute_events`. `INSERT` stays allowed (history keeps growing); balance
checks and corrections are later inserts. Tests insert a row, then assert that `UPDATE`
and `DELETE` fail with SQLSTATE 23514.

### 7.4 Immutable locked custody revisions

The strongest rule in the schema is that once an inventory revision is `LOCKED`, the
revision and every child row (items and confirmations) can never be changed or deleted.
Three triggers enforce it.

**Revision guard** (`custody_guard_revision_write`, `BEFORE INSERT OR UPDATE OR DELETE`
on `custody_revisions`):

- On `INSERT`, it refuses a row that starts already `LOCKED` — a revision can only be
  locked through real confirmations.
- On `DELETE`, if the old state is `LOCKED`, it raises.
- On `UPDATE`, if the old state is `LOCKED`, it raises. Otherwise, if the new state is
  `LOCKED`, it counts distinct confirming parties:
  ```sql
  IF (SELECT count(DISTINCT c.party)
        FROM custody_confirmations c
       WHERE c.revision_id = NEW.id) <> 2 THEN
      RAISE EXCEPTION 'custody revision % can only be locked after both parties confirmed', NEW.id
          USING ERRCODE = '23514';
  END IF;
  NEW.locked_at := COALESCE(NEW.locked_at, now());
  ```
  That means even a raw `UPDATE custody_revisions SET state = 'LOCKED'` is rejected
  unless two different parties have confirmations. When `NEW.state = 'SUPERSEDED'` it
  stamps `superseded_at`.
- In PL/pgSQL `NEW` is the row about to be written and `OLD` is the previous row;
  modifying `NEW.locked_at` before `RETURN NEW` changes what is stored.

**Child guard** (`custody_guard_revision_child_write`, `BEFORE INSERT OR UPDATE OR DELETE`
on `custody_revision_items` and `custody_confirmations`):

- Looks up the state of the revision named by `OLD.revision_id` (delete) or
  `NEW.revision_id` (insert/update).
- If that revision is `LOCKED`, raises.
- On update, refuses moving a child to a different revision.
- Note that on `UPDATE` of a confirmation both the append-only trigger and the child
  guard fire; either one rejects the change.

**Append-only trigger** on `custody_confirmations` additionally blocks editing or
deleting confirmations of non-locked revisions too.

Tests in `CustodyIntegrationTest` prepare a locked revision and then try, one by one:
updating the revision note, deleting the revision, inserting an item into it, updating
or deleting its items, and inserting/updating/deleting its confirmations. Every attempt
fails with `DataIntegrityViolationException`, and the row counts stay at 2 items and 2
confirmations.

**Why custom triggers raise `23514`?** Spring's SQL exception translator maps SQLState
class 23 (integrity constraint violation) to `DataIntegrityViolationException`. Using the
standard code means our custom guards behave like built-in constraints for every JDBC
client. The web layer will later translate that exception to a defined `409 Conflict`
problem response instead of a 500.

---

## 8. Persisting the Step 3 aggregates

### 8.1 Package layout and module boundaries

Inside each of `booking`, `fulfilment` and `custody`:

```
booking/
  package-info.java            @ApplicationModule(allowedDependencies = ...)
  internal/
    domain/                    pure state machines and enums (Step 3) - NO Spring/JDBC
    persistence/               row records + @Repository classes with SQL
    app/                       @Service classes owning @Transactional use cases
```

- `domain` stays pure and independently testable.
- `persistence` records are plain Java records: e.g. `RequestRecord(UUID id, UUID
  customerId, UUID providerId, RequestState state, long version, Instant createdAt,
  Instant updatedAt)`. `OrderRecord` embeds the pure `LaundryOrder` aggregate beside its
  `id` and `version`.
- `app` services combine repository calls with the state machines in one transaction.
- `custody.internal.domain.Party` (`CUSTOMER`, `PROVIDER`) was added so the service maps a
  party to the corresponding `RevisionCommand` (`CONFIRM_CUSTOMER`,
  `CONFIRM_PROVIDER`); the database stores the same two names in
  `custody_confirmations.party`.

`ModularityTest` still passes: no module imports another module's `internal` package, and
`shared` only gained `ConcurrentUpdateException`, a framework-free error type.

### 8.2 Walkthrough: `OrderRepository` and `OrderService`

`OrderRepository.update` shows the optimistic-lock SQL:

```java
@Transactional
public OrderRecord update(UUID id, LaundryOrder order, long expectedVersion) {
  String completedClause =
      order.state() == OrderState.COMPLETED
          ? ", completed_at = COALESCE(completed_at, now())"
          : "";
  String sql =
      "UPDATE fulfilment_orders"
          + " SET state = :state, hold = :hold, payment_status = :paymentStatus,"
          + "     processing_step = :processingStep, version = version + 1, updated_at = now()"
          + completedClause
          + " WHERE id = :id AND version = :expectedVersion";
  int rows = jdbc.sql(sql)
      .param("state", order.state().name())
      ...
      .update();
  if (rows != 1) {
    throw new ConcurrentUpdateException("Order " + id + " was changed by someone else");
  }
  return findById(id).orElseThrow();
}
```

The `WHERE id = :id AND version = :expectedVersion` clause is the whole optimistic
locking mechanism: if another transaction already bumped `version`, zero rows match and
we report a conflict instead of silently overwriting. `completed_at` is set only when the
new state is `COMPLETED`, using `COALESCE` to keep the first timestamp.

`OrderService` wraps each command:

```java
@Transactional
public OrderRecord apply(UUID orderId, OrderCommand command) {
  OrderRecord current = orders.findByIdForUpdate(orderId).orElseThrow();
  LaundryOrder next = current.order().apply(command);
  return orders.update(orderId, next, current.version());
}
```

Three steps in one transaction:

1. `findByIdForUpdate` runs `SELECT ... FROM fulfilment_orders WHERE id = :id FOR UPDATE`.
   If another transaction already holds the row lock, this one waits until it commits.
2. `current.order().apply(command)` runs the pure state machine. It throws
   `IllegalTransitionException` if the command is not legal (on hold, wrong state, unpaid
   confirmation, payment already recorded, …) — before any UPDATE, so nothing changes.
3. `orders.update(...)` writes the four aggregate columns with the optimistic version
   check and `version = version + 1`.

`OrderIntegrationTest` walks the complete happy path (`COLLECT` →
`SUBMIT_INVENTORY_REVISION` → `LOCK_INVENTORY_SAME_PRICE` → `START_PROCESSING` →
`ADVANCE_PROCESSING_STEP` ×2 → `PASS_RETURN_INSPECTION` → `RECORD_CASH_PAYMENT` →
`HAND_OVER` → `CONFIRM_DELIVERY` → `COMPLETED`, version 10, `completed_at` set), proves
that delivery timeout goes to `DELIVERY_UNCONFIRMED` and still requires cash before
`CONFIRM_DELIVERY`, and proves holds block commands until lifted. Transport legs are
persisted and advanced independently; moving a leg never touches the order row.

### 8.3 Optimistic locking vs row locks

Both mechanisms are used, for different jobs:

| | Optimistic locking (`version` column) | Pessimistic row lock (`SELECT ... FOR UPDATE`) |
|---|---|---|
| What it does | Update succeeds only if the row still has the version you read | Locks the row for the duration of the transaction; other writers wait |
| When it fails | Silent lost update becomes `ConcurrentUpdateException` | No failure; the waiting transaction reads the fresh committed state after the lock is released |
| Good for | Preventing overwrites from stale forms or read-modify-write without a lock | Short critical sections where a command must be evaluated against the latest state |
| Cost | No waiting, but caller must reload/retry | Waiting and potential deadlocks if many rows are locked in different orders |

**Why both?** The row lock serialises commands in services so the state machine always
sees the current state. The version check is a safety net at the repository boundary: if
someone updates a row with a stale `OrderRecord` (or a future code path forgets the
`FOR UPDATE`), the database refuses to overwrite newer data. The integration tests
demonstrate both: concurrent `ACCEPT_REQUEST` calls in `BookingIntegrationTest` result in
exactly one success and one `IllegalTransitionException` (the row lock made the second
thread see `ACCEPTED`), and direct stale updates throw `ConcurrentUpdateException`.

`SELECT ... FOR UPDATE` must run inside a transaction to be useful: the lock is held
until commit/rollback. That is why `findByIdForUpdate` is called by `@Transactional`
service methods, not from autocommit code.

### 8.4 Booking details

- `RequestRepository` stores `booking_requests` with `state`, `version`, timestamps.
  `RequestStateMachine` decides `ACCEPT_REQUEST`, `DECLINE_REQUEST`, `CANCEL_REQUEST`,
  `EXPIRE_REQUEST`, `CONVERT`.
- `QuotationRepository.create` inserts a new version in `SENT`; the database sets the
  `id`; a duplicate `SENT` for the same request hits the partial unique index and throws
  `DataIntegrityViolationException`.
- `QuotationRepository.updateState` has a small branch: reaching `ACCEPTED` also writes
  `accepted_at = now()`.
- `BookingService.transitionQuotation` locks the quotation row, applies
  `QuotationStateMachine.transition`, saves.

The partial unique index is the kind of invariant that is hard to get right in
application code under concurrency: two requests could each check "is there a SENT
quote?" and both see "no". The database index makes the check atomic.

### 8.5 Custody details

Three methods in `CustodyService` are worth reading closely.

**Dual confirmation** (`confirmRevision`):

```java
@Transactional
public RevisionRecord confirmRevision(UUID revisionId, Party party, UUID actorId) {
  RevisionRecord current = custody.findRevisionForUpdate(revisionId).orElseThrow();
  RevisionCommand command =
      party == Party.CUSTOMER
          ? RevisionCommand.CONFIRM_CUSTOMER
          : RevisionCommand.CONFIRM_PROVIDER;
  RevisionState next = RevisionStateMachine.transition(current.state(), command);
  custody.addConfirmation(revisionId, party.name(), actorId);
  return custody.updateRevisionState(revisionId, next, current.version());
}
```

The order is deliberate:

1. Lock the revision row.
2. Ask the pure machine for the next state. It rejects a second confirmation by the same
   party and rejects confirmation of an already `LOCKED` revision with
   `IllegalTransitionException`.
3. Insert the confirmation row. The child trigger checks that the revision is not locked
   yet; the unique `(revision_id, party)` constraint backs up the state machine.
4. Update the revision state. When the second distinct party confirms, the new state is
   `LOCKED`; the revision trigger verifies two distinct confirmations exist and sets
   `locked_at`.

If anything fails, the transaction rolls back, so a rejected confirmation leaves no row
behind.

**Concurrent confirmations.** Suppose the customer and the provider confirm at the same
instant. Both transactions call `confirmRevision`.

- Transaction A acquires `FOR UPDATE` on the revision row; transaction B blocks on the
  same lock.
- A sees `OPEN`, inserts `CUSTOMER`, moves state to `CONFIRMED_BY_CUSTOMER`, commits,
  releases the lock.
- B now reads the committed row (`READ COMMITTED` re-reads the updated row after the
  lock wait): state is `CONFIRMED_BY_CUSTOMER`. `CONFIRM_PROVIDER` is legal from that
  state; B inserts `PROVIDER`, updates to `LOCKED` (two distinct parties exist),
  commits.

Result: both confirmations are recorded, the revision is `LOCKED` exactly once, version
is 2, two confirmation rows exist. `CustodyIntegrationTest.concurrentConfirmationsLockRevisionExactlyOnce`
starts two threads behind a `CyclicBarrier` and asserts exactly that. Without the row
lock, both transactions could read `OPEN`, both insert their confirmation, and the
optimistic version check would let only one update succeed — leaving the revision
half-confirmed instead of locked, requiring a retry. The row lock turns the race into a
clean serialisation.

**Corrections** (`submitCorrection`): lock the previous revision, apply `SUPERSEDE`
through the pure machine (rejects a locked revision), update it to `SUPERSEDED`
(trigger stamps `superseded_at`), then create the next revision in `OPEN` with the next
`revision_number` and new item lines — all in one transaction. The partial unique index
`custody_revisions_one_active_per_record` ensures there is never more than one active
revision per custody record, so the supersede must happen before the insert.

**Revision numbering**: `createRevision` first locks the parent `custody_records` row,
computes `COALESCE(MAX(revision_number), 0) + 1`, then inserts the revision and its
items. Locking the parent serialises two simultaneous submissions on the same record so
they cannot pick the same number. Each item's `line_total` is computed by PostgreSQL as
`ROUND(quantity * unitPrice, 2)` so decimal rounding follows the database's `numeric`
rules.

---

## 9. Integration tests with Testcontainers

### 9.1 Why a real database?

Unit tests with an in-memory database (H2) or mocks would not prove what we care about:
PostGIS extension, `uuidv7()`, partial unique indexes, PL/pgSQL triggers, PostgreSQL
`numeric` rounding, `FOR UPDATE` locking across real connections, and SQLSTATE codes.
Testcontainers starts a real Docker container from the same `postgis/postgis:18-3.7`
image used by `infra/compose.yaml`, so tests and local development agree on the engine.

### 9.2 `PostgresTestSupport` explained

`backend/src/test/java/com/laundry/PostgresTestSupport.java` is a small abstract base
class shared by the integration tests:

```java
public abstract class PostgresTestSupport {

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
              DockerImageName.parse("postgis/postgis:18-3.7").asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("laundry")
          .withUsername("laundry")
          .withPassword("change-me-local");

  static {
    POSTGRES.start();
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("classpath:db/migration")
        .load()
        .migrate();
  }

  @DynamicPropertySource
  static void datasourceProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  protected static PostgreSQLContainer postgres() {
    return POSTGRES;
  }
}
```

Why each piece is there:

- **Static singleton container** — started once per test JVM and shared by all test
  classes. Starting a PostGIS container takes several seconds; doing it once keeps the
  suite fast. Testcontainers 2.0.5's PostgreSQL class lives in
  `org.testcontainers.postgresql`.
- **`.asCompatibleSubstituteFor("postgres")`** — Testcontainers checks that the image is
  a known PostgreSQL image. `postgis/postgis` is not on its allow-list, so we explicitly
  declare it compatible; otherwise class initialisation fails with "Failed to verify
  that image ... is a compatible substitute for 'postgres'".
- **Static initializer** — starts the container and runs Flyway with the exact production
  migrations before any test runs. SQL-only tests can then use `DriverManager` directly;
  Spring tests also run Flyway validation at startup and see "schema is up to date".
- **`@DynamicPropertySource`** — Spring needs the random mapped port of the container,
  which is only known at runtime. This static method registers properties into the
  Spring `Environment` of every subclass's test context.
- **`postgres()` accessor** — `SchemaIntegrationTest` opens plain JDBC connections to the
  same container to issue raw SQL and assert SQLSTATE codes.

Testcontainers also starts **Ryuk**, a tiny sidecar container that watches the test JVM
and removes test containers when it exits, even if the build is killed.

### 9.3 Rules for writing these tests

1. **Do not annotate tests with `@Transactional`.** Spring test transactions roll back
   after each test, which is convenient for simple CRUD, but it hides commits from other
   threads and prevents the concurrency tests from working. Services already open their
   own transactions; tests let them commit.
2. **Generate unique fixtures.** Each test creates requests/orders/custody records with
   random UUIDs (`UUID.randomUUID()`), so tests do not depend on cleanup order or share
   state. The database lives only for the test JVM.
3. **Prove database guards with raw SQL.** For `CHECK`, index and trigger behaviour, use
   `JdbcClient` (in Spring tests) or JDBC `PreparedStatement` (in `SchemaIntegrationTest`)
   to attempt the forbidden statement and assert the failure (`DataIntegrityViolationException`
   or SQLSTATE). This tests the database itself, not the Java state machine that would
   reject the command earlier.
4. **Test the real state-machine path as well.** Service tests call
   `BookingService`, `OrderService`, `CustodyService` and assert the persisted record,
   `version`, timestamps, row counts and follow-up reads.
5. **Concurrency tests use a barrier.** `CyclicBarrier(2)` makes two threads call the
   service at the same moment; `ExecutorService` runs them; `Future.get()` collects
   results. The final state is then re-read from the service to prove what was committed.

### 9.4 The 22 new tests

| Test class | Tests | What they prove |
|---|---|---|
| `SchemaIntegrationTest` | 7 | PostGIS 3.7.0 available; exactly 9 migrations applied successfully; all 48 module tables exist with module prefixes; `uuidv7()` generates version-7 UUIDs by default; default policies/reference data seeded; audit and ledger rows are append-only; money/currency checks reject bad rows |
| `BookingIntegrationTest` | 4 | Request lifecycle persists with versions and illegal commands change nothing; stale optimistic write throws `ConcurrentUpdateException`; partial unique index allows only one `SENT` quotation and supersede/reissue works (`accepted_at` set); two concurrent `ACCEPT_REQUEST` calls → one success, one `IllegalTransitionException`, final version 1 |
| `OrderIntegrationTest` | 6 | Happy path reaches `COMPLETED` only when paid, with `completed_at` and version 10; delivery timeout goes to `DELIVERY_UNCONFIRMED` (never auto-completes) and still requires cash; holds block commands and resume; stale update is rejected; raw SQL cannot violate order `CHECK`s; transport legs have isolated state, unique leg types and reject bad modes |
| `CustodyIntegrationTest` | 5 | Dual confirmation locks revision and computes line totals; every mutation of a locked revision and its children is rejected; raw SQL cannot lock without two confirmations, duplicate party is rejected, cannot insert a revision already `LOCKED`; correction supersedes previous revision and restarts confirmation, cannot supersede locked; concurrent customer+provider confirmations lock exactly once |

The previous 51 tests from Steps 1–3 still run unchanged (they include the pure state
machine examples and jqwik properties). Total: **73 tests**.

### 9.5 Running the tests

Docker must be running (Docker Desktop or another engine). From `backend/`:

```powershell
# all tests (unit + integration)
.\mvnw.cmd -B test

# only the schema checks
.\mvnw.cmd -B test "-Dtest=SchemaIntegrationTest"

# booking / fulfilment / custody integration tests
.\mvnw.cmd -B test "-Dtest=BookingIntegrationTest,OrderIntegrationTest,CustodyIntegrationTest"
```

The first run pulls (if missing) `postgis/postgis:18-3.7` and the tiny Ryuk image; after
that, startup is local. If Docker is not running, class initialisation fails with
"Could not find a valid Docker environment" — start Docker and rerun.

---

## 10. Jenkins: Testcontainers inside a container and a database-aware smoke test

### 10.1 Running Testcontainers inside the Jenkins container

Our local Jenkins is itself a Docker container (`infra/jenkins/compose.yaml`) with the
host's `/var/run/docker.sock` mounted so the pipeline can run `docker build` and
`docker run`. Testcontainers inside that container has a subtle networking problem:

- Testcontainers asks the Docker daemon to start a PostGIS container and maps its port
  5432 to a **random port on the Docker host**.
- The Spring test then connects to `localhost:<randomPort>`.
- Inside the Jenkins container, `localhost` is Jenkins itself, not the Docker host — so
  the connection would fail.

The fix is two lines of configuration:

```yaml
environment:
  TESTCONTAINERS_HOST_OVERRIDE: host.docker.internal
extra_hosts:
  - "host.docker.internal:host-gateway"
```

- `TESTCONTAINERS_HOST_OVERRIDE` tells Testcontainers to build JDBC URLs and Ryuk URLs
  with the name `host.docker.internal` instead of `localhost`.
- `extra_hosts` makes that name resolve to the Docker host gateway inside the Jenkins
  container (on Linux hosts where Docker Desktop's magic name is absent; harmless on
  Docker Desktop where it already resolves).

The container was recreated with `docker compose -f infra/jenkins/compose.yaml up -d
--force-recreate` so the new environment and hosts entry took effect. The Jenkins home
volume (job configuration, Maven cache) is preserved.

### 10.2 The new image smoke test

Previously the smoke stage ran the app image alone and checked `/actuator/health`. Now
the app needs PostgreSQL at startup, because Flyway connects before the context is ready.
The stage in `Jenkinsfile` now:

1. Creates a per-build Docker network `laundry-smoke-net-<build>`.
2. Starts an ephemeral `postgis/postgis:18-3.7` container on it with alias `postgres`,
   database/user `laundry` and a throwaway password, and waits with `pg_isready` until it
   accepts connections.
3. Starts the built image `laundry-backend:build-<n>` on the same network with
   `DB_HOST=postgres`, `POSTGRES_PORT=5432`, `POSTGRES_DB`, `POSTGRES_USER`,
   `POSTGRES_PASSWORD`.
4. Polls `/actuator/health` from inside the app container with bash `/dev/tcp` (no helper
   image needed). Because the health indicator includes the datasource, `UP` means:
   - the packaged jar started,
   - Flyway migrated the empty PostgreSQL database with all 9 migrations,
   - the datasource connected successfully,
   - Tomcat serves the health endpoint.
5. A `trap ... EXIT` always removes both containers and the network, even on failure,
   and prints app/database logs when the health poll times out.

This closes the gap between "the jar passed tests" and "the packaged artifact actually
boots against PostgreSQL", without touching the developer's local Compose database.

### 10.3 Jenkins evidence

The first build with the new pipeline was **build #7** on 2026-12-28 (commit `b3f1b0a`)
and it finished **SUCCESS**:

- the Maven stage ran inside the Jenkins container and logged
  `Tests run: 73, Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`;
- the Testcontainers tests (`CustodyIntegrationTest`, `SchemaIntegrationTest`,
  `BookingIntegrationTest`, `OrderIntegrationTest`, `ApplicationSmokeTest`) passed in
  that same container, proving that `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal`
  and the `extra_hosts` entry let Jenkins reach the mapped port of the throwaway PostGIS
  container;
- the image stage built `laundry-backend:build-7`, started an ephemeral
  `postgis/postgis:18-3.7` on a per-build network, started the app against it, and the
  poll returned `{"groups":["liveness","readiness"],"status":"UP"}` (about 16 seconds
  from app container start to `UP`, which includes Flyway applying all 9 migrations to
  the empty database);
- the `trap` removed both smoke containers and the network, and the build ended with
  `Pipeline passed: jar archived, image laundry-backend:build-7 built and smoke-tested
  against PostgreSQL`.

---

## 11. Verified results

### 11.1 Local verification

```
cd backend
.\mvnw.cmd -B clean verify
```

Result (final local run before the documentation commit):

```
[INFO] Tests run: 73, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

`clean verify` also ran Spotless (formatting check), Maven Enforcer (Java 25 / Maven
3.9.16+), Error Prone with `-Xlint:all -Werror`, Spring Modulith's `ModularityTest`, the
pure state-machine tests and jqwik property tests from Step 3, and all 22 Testcontainers
integration tests from Step 4.

Additional local verification:

- Ran the packaged jar on port 18080 against the local Compose PostgreSQL 18.7 + PostGIS
  3.7.0. Flyway applied 9 migrations (`now at version v009`, 0.678 s) and
  `/actuator/health` returned `{"groups":["liveness","readiness"],"status":"UP"}`.
- Local `flyway_schema_history`: versions 001–009, all `success = true`.
- Local database: 50 base tables (48 module tables + `spatial_ref_sys` +
  `flyway_schema_history`).

### 11.2 Jenkins verification

[Jenkins](http://localhost:8081/job/laundry-platform/7/) build **#7** for commit
`b3f1b0a` (`feat(persistence): add PostgreSQL Flyway schema, JDBC persistence and
Testcontainers tests`) finished **SUCCESS** in 463,447 ms (about 7 min 43 s; Maven had
to download the new JDBC, Flyway and Testcontainers dependencies on this build):

- **Maven stage:** `Tests run: 73, Failures: 0, Errors: 0, Skipped: 0`, `BUILD
  SUCCESS`; integration tests ran in the Jenkins container against the Docker daemon on
  the host.
- **Docker image stage:** built `laundry-backend:build-7` from the packaged jar.
- **Image smoke test:** started ephemeral `postgis/postgis:18-3.7` plus
  `laundry-backend:build-7` on `laundry-smoke-net-7`; `GET /actuator/health` returned
  `{"groups":["liveness","readiness"],"status":"UP"}`; containers and network were
  removed afterwards.
- **Archived artifact:** the executable jar and JUnit reports from the run.

---

## 12. Troubleshooting and pitfalls

| Symptom | Cause and fix |
|---|---|
| `Could not find a valid Docker environment` | Docker engine is not running or not reachable. Start Docker Desktop/engine and rerun. |
| `Failed to verify that image 'postgis/postgis:18-3.7' is a compatible substitute for 'postgres'` | Missing `.asCompatibleSubstituteFor("postgres")` on `DockerImageName` (already handled in `PostgresTestSupport`). |
| `Validate failed: Migrations have failed validation ... checksum mismatch` | An already applied `V*.sql` file was edited. Restore the file and write a new `V010__...sql`; for a disposable local database, `docker compose -f infra/compose.yaml down -v` and restart. |
| Flyway warns `extension "postgis" already exists, skipping` | Harmless: the PostGIS image installs it already; `CREATE EXTENSION IF NOT EXISTS` is still correct on plain PostgreSQL images. |
| Test hangs or fails connecting to `localhost:<random port>` **inside Jenkins** | Testcontainers needs `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal` and `extra_hosts: host.docker.internal:host-gateway`; recreate the Jenkins container after changing Compose config. |
| Smoke test app container cannot reach PostgreSQL | The app must use the Docker network name and internal port (`DB_HOST=postgres`, `POSTGRES_PORT=5432`), not the host port `5433`. |
| `DataIntegrityViolationException` instead of `IllegalTransitionException` | A database guard fired. In normal service flow the pure state machine rejects illegal commands first; if you see this, code bypassed it or issued raw SQL. Both errors should become a 409 response in the web layer. |
| Concurrency test always passes trivially or deadlocks | Check that the test class is **not** `@Transactional`; each thread must commit its own service call. |
| `PSQLException: relation ... already exists` on migration | A table was created outside Flyway or a migration was partially applied manually. On a disposable DB, recreate it; never edit applied migrations. |

---

## 13. Exercises

1. **Add a forward migration.** Create `V010__booking_request_cancellation.sql` adding
   `cancellation_reason text` to `booking_requests` with a check that it is only set when
   `state = 'CANCELLED'` (write the constraint carefully: existing rows are not
   cancelled). Restart the app against the local DB; observe Flyway applying version 10
   only. Then try editing `V001` and see validation fail.
2. **Query a new repository method.** Add `List<RequestRecord> findByCustomer(UUID
   customerId)` to `RequestRepository` with an ordered query, and an integration test that
   creates two requests for the same customer and one for another.
3. **Attack a locked revision manually.** Using `psql` (or `JdbcClient` in a test), lock a
   revision through `CustodyService`, then try `UPDATE`, `DELETE`, inserting an item and
   deleting a confirmation. Read the SQLSTATE and the message: explain which trigger or
   constraint fired in each case.
4. **Race two order commands.** Write a test where two threads call
   `OrderService.apply(orderId, OrderCommand.COLLECT)` on the same order at the same
   time. Assert one succeeds, one receives `IllegalTransitionException`, and the final
   state is `AWAITING_INTAKE` with version 1.
5. **Version a policy.** Insert commission policy version 2 at `0.1200` in a test. Create
   a new order with the new rate; verify an older order's `commission_rate` snapshot is
   unchanged.
6. **Add an invariant at both layers.** Pick a rule not yet enforced (for example
   "a locked revision's total must equal the sum of its item line totals"). Add a CHECK
   or trigger? Think about maintenance: which layer owns it, and how does the pure state
   machine reflect it?

---

## 14. Glossary

| Term | Meaning |
|---|---|
| **JDBC** | Java's standard API for talking to relational databases; drivers implement it. |
| **JDBC driver** | Library that translates JDBC calls into a database's protocol (`org.postgresql:postgresql`). |
| **DataSource** | Java interface that hands out database connections; Spring Boot configures one from `spring.datasource.*`. |
| **Connection pool / HikariCP** | Reusable pool of open connections so requests do not pay connection setup each time. |
| **`JdbcClient`** | Spring's fluent SQL facade over JDBC with named parameters, `query`, `update`, `RETURNING` support and exception translation. |
| **`RowMapper`** | Function that maps one `ResultSet` row to a Java object. |
| **Transaction** | Unit of work that commits all statements or rolls them back together (ACID). |
| **`@Transactional`** | Spring annotation that opens/commits/rolls back a transaction around a method via a proxy. |
| **ACID** | Atomicity, Consistency, Isolation, Durability. |
| **Optimistic locking** | Detect conflicting concurrent updates by checking a `version` value in the `UPDATE ... WHERE`; loser gets an error and retries. |
| **Pessimistic lock / `SELECT ... FOR UPDATE`** | Lock rows for the rest of the transaction so other writers wait. |
| **`ConcurrentUpdateException`** | Project error thrown when an optimistic update affected zero rows. |
| **Flyway** | Migration tool that applies versioned SQL files in order and records checksums in `flyway_schema_history`. |
| **Migration** | One versioned SQL file changing the schema/data; forward-only once applied. |
| **Checksum** | Hash Flyway stores per migration to detect edits to already-applied files. |
| **Partial index** | Index over only rows matching a `WHERE` condition; supports partial unique constraints. |
| **`CHECK` constraint** | Row-level boolean rule enforced by PostgreSQL on insert/update. |
| **Foreign key** | Constraint that a column's value exists in another table; used only within a module here. |
| **Trigger** | PostgreSQL function invoked automatically before/after insert/update/delete on a table. |
| **PL/pgSQL** | PostgreSQL's procedural language used for trigger functions; `NEW`/`OLD`/`TG_OP` are special variables. |
| **SQLSTATE** | Five-character standard error code; `23514` = check violation, `23505` = unique violation, `23503` = foreign key violation. |
| **UUIDv7** | Time-ordered UUID version; PostgreSQL 18 `uuidv7()` generates it. |
| **`timestamptz`** | PostgreSQL timestamp with time zone; stores an instant and renders in session time zone. |
| **JSONB** | Binary JSON column type that can be indexed and queried; used for immutable snapshots. |
| **PostGIS** | PostgreSQL extension adding geometry/geography types and spatial indexes. |
| **GiST index** | Generalized Search Tree index used for spatial lookups on geography/geometry. |
| **`RETURNING`** | PostgreSQL clause returning inserted/updated rows from the same statement. |
| **`numeric` / `BigDecimal`** | Exact decimal SQL type / Java class used for money and quantities. |
| **Testcontainers** | Library that starts disposable Docker containers from tests and stops them afterwards. |
| **Ryuk** | Testcontainers sidecar container that reaps test containers when the JVM exits. |
| **`@DynamicPropertySource`** | Spring Test annotation registering runtime properties (e.g. container URL/port) into the test context. |
| **`@SpringBootTest`** | Spring Boot test annotation loading the full application context. |
| **`@AutoConfigureMockMvc`** | Test annotation that configures Spring MVC's mock web layer for calling endpoints without a real server. |

---

## 15. What comes next

**Step 5 - Money value type, double-entry ledger and zero-sum property test.** Using
the `money_ledger_accounts` / `money_ledger_entries` tables created here, Step 5 adds an
exact `Money` value type (amount + currency, no floating point), a posting service that
writes balanced DEBIT/CREDIT lines in one transaction, the cash-first commission
receivable flow, and a jqwik property proving every posting sums to zero per currency.

After that, Step 6 brings identity (OTP challenges, sessions, roles, Spring Security),
audit events/outbox wiring and the idempotency filter; the web API will map
`IllegalTransitionException`, `ConcurrentUpdateException` and
`DataIntegrityViolationException` to consistent `409 Conflict` problem responses.

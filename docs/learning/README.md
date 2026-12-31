# Learning guides — building the Laundry Platform step by step

This folder is the learning companion to the code. We build the project in **small steps**
that follow the architecture plan (Phase 0 → Phase 1 → Phase 2 → extensions). After each
step:

- the code compiles, the tests are green and the app runs;
- one guide in this folder explains **what** was built, **why**, and **which technology**
  it teaches, line by line where it matters.

Read the guide for the step first, then open the code next to it.

---

## Index

| Step | Plan phase | Guide | What you learn |
|---|---|---|---|
| 1 | Phase 0 — Foundations | [01-foundations.md](01-foundations.md) | Monorepo layout, Maven wrapper, `pom.xml`, parent POM and BOMs, lifecycle phases and plugins, Spring Boot auto-configuration, embedded Tomcat, Actuator health, Spring Modulith modules and the boundary test, JUnit 5 + MockMvc |
| 2 | Phase 0 — Foundations | [02-developer-workflow.md](02-developer-workflow.md) | Maven quality gates (Spotless, Error Prone + `-Werror`, Enforcer), Docker images and Dockerfiles, Docker Compose health checks, bootstrap scripts, SeaweedFS vs MinIO, Jenkins controller/agent/stages and a Declarative Pipeline with artifacts, JUnit reports and an image smoke test |
| 3 | Phase 1 — Core domain | [03-state-machines.md](03-state-machines.md) | Canonical state catalogue, pure Java state machines (order with separate hold, payment and processing step; request; quotation; transport leg; inventory revision with dual confirmation), immutable aggregates, JUnit 5 examples and jqwik property-based tests over 10,000 random command sequences per machine |
| 4 | Phase 1 — Core domain | [04-database-and-persistence.md](04-database-and-persistence.md) | PostgreSQL 18 + PostGIS in Docker, data types (UUIDv7, `timestamptz`, `numeric` money, JSONB snapshots), the 9 baseline Flyway migrations (48 module tables; the schema now has 17 migrations / 57 tables), `CHECK` constraints, partial unique indexes, append-only and immutable-custody triggers, Spring JDBC `JdbcClient`, HikariCP, `@Transactional` services, optimistic version vs `SELECT ... FOR UPDATE`, Testcontainers integration tests (including concurrent confirmations) and a database-aware Jenkins smoke test |
| 5 | Phase 1 — Core domain | [05-money-and-ledger.md](05-money-and-ledger.md) | Exact `Money` and `CurrencyCode` value objects with `BigDecimal` (no floating point, `HALF_UP` rounding, no mixed-currency arithmetic), double-entry bookkeeping (debit/credit, receivable vs revenue, cash-first commission posting), versioned commission policies and immutable per-order snapshots taken by a same-transaction Spring event, one-transaction cash recording under a row lock, deferred PostgreSQL constraint trigger enforcing one currency and zero sum at commit (`V010`), reconciliation canary, and jqwik property tests proving accepted postings sum to zero |
| 6 | Phase 1 — Core domain | Code: `backend/src/main/java/com/laundry/identity/` and `shared/web/` | Identity: password auth (V013), Bearer session tokens (V014), roles, Spring Security, JSON error shape, `event_publication` registry and actor-scoped idempotency keys (V011) |
| 7 | Phase 2 — First slice | [07-quotation-and-order.md](07-quotation-and-order.md) (see also `booking`, `fulfilment`, `custody` code) | Provider registration and catalog, quotation-to-order bridge, custody dual-confirmation flow, evidence upload, price gate |
| 8+ | Phase 2 — Extensions | Feature code in `backend/src/main/java/com/laundry/provider/` and `frontend/` | Provider posts + feed + comments + Clean stars (V015/V016), client requests + provider quotes + delivery pricing (V017), pickup evidence confirmation API (V018), Next.js PWA integration |

The order may be adjusted as we go — this table is updated whenever a step is finished.

---

## Prerequisites on this machine

| Tool | Version found | Needed for |
|---|---|---|
| JDK | 27.0.1.1 (`java -version`) | running Maven and the app; the build compiles at Java 25 level |
| Maven | not on PATH — use `backend\mvnw.cmd` (Maven 3.9.16) | building and testing |
| Node.js | v26.15.1 | the Next.js PWA in `frontend/` |
| Docker | 29.10.2 | local dependencies from Step 2 (PostgreSQL, SeaweedFS, Mailpit), the backend image and the local Jenkins controller |
| Jenkins | 2.580.3, inside the local Docker image (`infra/jenkins/`) | running the pipeline locally on <http://localhost:8081> |
| Git | 2.53.0 | version control |

Everything else (Maven itself, all Java libraries) is downloaded by the Maven Wrapper on
first use and cached in `C:\Users\choua\.m2` (`wrapper\dists` for Maven, `repository`
for jars).

---

## Ground rules for every step

1. **One step at a time.** No step starts until the previous one is green.
2. **Every step ends with:** `.\mvnw.cmd test` passing, `.\mvnw.cmd spring-boot:run`
   working, the frontend building (`npm run build`), and the step's guide written here.
3. **We keep the plan's decisions** (ADRs in [`../adr/`](../adr/README.md)) and write a new
   ADR whenever we change or add a significant decision. ADR 012 records the switch from
   the plan's Gradle tooling to Maven, ADR 013 the switch to Jenkins CI/CD, ADR 014
   SeaweedFS instead of MinIO for local object storage, ADR 015 the canonical state
   catalogue and pure state machines, ADRs 016–017 the SQL-first persistence stack and
   the module-owned, database-enforced schema, ADR 018 exact money, commission snapshots
   and the cash-first double-entry ledger, and ADR 019 the provider posts, client
   requests/quotes and pickup evidence schema.
4. **Every new concept gets a short explanation** in the guide of the step that introduces it.

---

## Quick command reference (backend)

Run from `laundry-platform\backend`:

| Command | What it does |
|---|---|
| `.\mvnw.cmd spotless:apply` | auto-format Java with Google Java Format |
| `.\mvnw.cmd -B clean verify` | full local CI gate: Enforcer, Spotless, Error Prone, tests, jar (118 tests) |
| `.\mvnw.cmd test` | compiles and runs all tests |
| `.\mvnw.cmd test "-Dtest=ModularityTest"` | runs one JUnit test class only |
| `.\mvnw.cmd -B test "-Dtest=OrderStateMachinePropertyTest"` | runs one jqwik property test class (seeded random command sequences) |
| `.\mvnw.cmd -B test "-Dtest=LedgerBalancePropertyTest,MoneyPropertyTest"` | runs the Step 5 jqwik property tests (zero-sum ledger postings, exact money arithmetic) |
| `.\mvnw.cmd -B test "-Dtest=SchemaIntegrationTest"` | runs the schema checks against a throwaway Testcontainers PostgreSQL 18 + PostGIS (Docker must be running) |
| `.\mvnw.cmd -B test "-Dtest=BookingIntegrationTest,OrderIntegrationTest,CustodyIntegrationTest,MoneyIntegrationTest"` | runs the module persistence, ledger and concurrency tests against Testcontainers |
| `.\mvnw.cmd spring-boot:run` | starts the app on <http://localhost:8080> (stop with `Ctrl+C`); the local Compose PostgreSQL must be running |
| `.\mvnw.cmd package` | tests + packages the executable jar |
| `.\mvnw.cmd clean` | deletes the build output directory |
| `.\mvnw.cmd clean package` | clean build + executable jar |
| `.\mvnw.cmd compile` | compiles main code only (no tests) |
| `.\mvnw.cmd dependency:tree` | prints the resolved dependency graph with versions |
| `.\mvnw.cmd help:effective-pom` | prints the POM after inheriting the Spring Boot parent |
| `.\mvnw.cmd --version` | prints the Maven and Java versions in use |

Add `-B` (e.g. `.\mvnw.cmd -B test`) for batch mode: plain log lines, no progress-bar
noise.

## Quick command reference (frontend)

Run from `laundry-platform\frontend`:

| Command | What it does |
|---|---|
| `npm ci` | deterministic install from `package-lock.json` |
| `npm run dev` | start the Next.js dev server on <http://localhost:3000> |
| `npm run build` | static export to `frontend/out/` |
| `npm run preview` | serve `frontend/out/` on port 3000 (`scripts/serve.mjs`) |
| `npm run lint` | run Next.js ESLint checks |

## Quick command reference (repository root)

| Command | What it does |
|---|---|
| `.\scripts\bootstrap.ps1 -StartInfra` | check prerequisites, create `.env`, start local PostgreSQL/SeaweedFS/Mailpit |
| `docker compose -f infra/compose.yaml ps` | show health of local dependencies |
| `docker compose -f infra/jenkins/compose.yaml up -d --build` | start the local Jenkins controller on <http://localhost:8081> |
| `docker build -t laundry-backend:local -f backend/Dockerfile backend` | build the backend image by hand |
| `docker run --rm -p 127.0.0.1:18080:8080 laundry-backend:local` | run the image on port 18080 |

## Demo accounts

All demo accounts use password `Iclean2026!`:

| Role | Email |
|---|---|
| `CUSTOMER` | `client@iclean.local` |
| `PROVIDER` | `provider@iclean.local` |
| `ADMIN_SUPER_ADMIN` | `admin@iclean.local` |
| `ADMIN_VERIFIER` | `verifier@iclean.local` |
| `ADMIN_SUPPORT` | `support@iclean.local` |
| `ADMIN_FINANCE` | `finance@iclean.local` |

Seeded provider businesses also exist at `atlas@iclean.local`, `ocean@iclean.local`,
`rabat@iclean.local` and `marrakech@iclean.local`.

See [02-developer-workflow.md](02-developer-workflow.md) for what each container/CI
command means and how the Jenkins pipeline uses them.

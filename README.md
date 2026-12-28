# Laundry Platform

A trust-first laundry marketplace for Morocco: customers book laundry providers, agree a
price, verify the items together, track processing and confirm the return. The product's
value is **verifiable custody** — who held which items, in what condition, from collection
to return.

This repository is the step-by-step build of the architecture and delivery plan
(*Laundry Marketplace: Architecture and Delivery Plan*, Dec 2026). It is also a learning
project: every step is explained in [`docs/learning/`](docs/learning/README.md).

> The earlier `laundry-marketplace/` scaffold (Maven, Thymeleaf, MongoDB) is a separate,
> unrelated project. This repository is the clean implementation of the audited plan:
> Spring Boot 4.2, Spring Modulith, PostgreSQL 18 + PostGIS, Next.js web clients, with
> the backend built by **Maven** (a deliberate switch from the plan's Gradle tooling
> choice — see [ADR 012](docs/adr/012-maven-build-tool.md)).

---

## Status

| Step | Plan phase | What was built | Learning guide |
|---|---|---|---|
| 1 | Phase 0 — Foundations | Monorepo skeleton, Maven + Spring Boot 4.2 + Spring Modulith backend, 10 module placeholders with enforced boundaries, Actuator health endpoint, first tests | [01-foundations.md](docs/learning/01-foundations.md) |
| 2 | Phase 0 — Foundations | Developer workflow: Spotless + Error Prone build gates, local Compose stack (PostgreSQL 18 + PostGIS, SeaweedFS S3, Mailpit), non-root backend runtime image, bootstrap scripts, Jenkins Pipeline (`Jenkinsfile`) building, testing, archiving and smoke-testing the image | [02-developer-workflow.md](docs/learning/02-developer-workflow.md) |
| 3 | Phase 1 — Core domain | Canonical state catalogue and five pure Java state machines (request, quotation, order with separate hold/payment/processing step, transport leg, inventory revision with dual confirmation), tested by JUnit 5 examples and jqwik properties over 52,000 random cases (10,000-try command sequences per machine) | [03-state-machines.md](docs/learning/03-state-machines.md) |
| 4 | Phase 1 — Core domain | Database foundation: PostgreSQL 18 + PostGIS, 9 Flyway migrations with 48 module-prefixed tables and seeded policies, Spring JDBC persistence for booking/fulfilment/custody, database-enforced invariants (`CHECK`s, partial unique index for one `SENT` quotation, append-only history, immutable locked custody revisions), optimistic versions and row locks, 22 Testcontainers integration tests, Jenkins smoke test with a real database | [04-database-and-persistence.md](docs/learning/04-database-and-persistence.md) |
| 5 | Phase 1 — Core domain | Exact money and the ledger: `Money`/`CurrencyCode` value types (BigDecimal, scale 2, no mixed-currency arithmetic), versioned commission policy with immutable per-order snapshots taken in the order-creation transaction via `OrderCreated`, cash-first double-entry posting (DEBIT `provider_receivable` / CREDIT `platform_revenue`), deferred PostgreSQL trigger enforcing one currency and zero sum at commit (`V010`), reconciliation canary, jqwik properties over 29,500 new cases proving accepted postings balance exactly, 45 new tests (118 total), Jenkins build #9 |
| 6 | Phase 1 — Core domain | Identity, security and durable events: `currentActor()` / `requireRole()` via Spring Security session cookie, `UnauthenticatedException` / `ForbiddenException` problem details, `event_publication` durable event registry, actor-key-scoped idempotency keys, V011 migration |
| 7 | Phase 2 — First vertical slice | Provider registration & catalog: provider profiles (DRAFT/PENDING_VERIFIED/LISTABLE), service offerings with pricing (WASH_AND_FOLD etc.), city-based catalog search, provider `findOffering()` by category+service, persistence via JDBC `JdbcClient`, V011+ V012 migrations | [05-money-and-ledger.md](docs/learning/05-money-and-ledger.md) |

The roadmap of the whole build lives in [docs/learning/README.md](docs/learning/README.md).

---

## Repository layout

```
laundry-platform/
├── backend/      Spring Boot application, one package per module   (Maven, Java 25)
├── apps/         web/ (customer + provider PWA) and admin/ console  (Next.js, from Phase 2)
├── packages/     generated API client, shared UI, translations      (from Phase 2)
├── contracts/    openapi.yaml and event schemas                     (from Phase 2)
├── infra/        local Compose stack + local Jenkins              (Caddy/OpenTofu/dashboards later)
├── scripts/      bootstrap scripts now (seed, backup, restore later)
├── docs/         ADRs, learning guides, diagrams, runbooks
├── Jenkinsfile   CI/CD pipeline definition (Declarative Pipeline)
└── .env.example  names of environment variables, no values
```

---

## Quick start (backend only)

Prerequisites: a JDK 25 or newer (this machine has JDK 27; the build compiles at the
Java 25 language level), Git, and Docker (engine + Compose plugin). Maven is **not**
required on your PATH — the repository ships the Maven Wrapper (`mvnw.cmd` on Windows,
`mvnw` on macOS/Linux), which downloads and runs Maven 3.9.16 on first use.

From the repository root:

```powershell
.\scripts\bootstrap.ps1 -StartInfra   # check tools, create .env, start local deps
cd backend
.\mvnw.cmd -B clean verify            # Enforcer, Spotless, Error Prone, tests, jar
.\mvnw.cmd spotless:apply             # auto-format Java if the gate fails
.\mvnw.cmd spring-boot:run            # starts the app on http://localhost:8080
```

Then open <http://localhost:8080/actuator/health>. Expected response:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

Stop the app with `Ctrl+C`. The local dependencies started by bootstrap are PostgreSQL 18
+ PostGIS on `127.0.0.1:5433`, SeaweedFS S3 on `127.0.0.1:9000` and Mailpit UI on
<http://localhost:8025>. Since Step 4 the backend connects to PostgreSQL at startup and
Flyway applies the schema automatically; Step 5 adds the exact money types, commission
snapshots and the double-entry ledger (no HTTP endpoints yet). Object storage uploads and
email notifications are wired in later steps. See [`infra/README.md`](infra/README.md),
the [data model](docs/data-model.md), [Step 4](docs/learning/04-database-and-persistence.md)
and [Step 5](docs/learning/05-money-and-ledger.md).

### Run the Jenkins pipeline locally

```powershell
docker compose -f infra/jenkins/compose.yaml up -d --build
# open http://localhost:8081 and create a Pipeline job from SCM:
#   repository https://github.com/chouaibbouslamti/laundry-platform.git
#   branch */main, script path Jenkinsfile (or POST infra/jenkins/job.xml)
```

`Jenkinsfile` runs `./mvnw -B clean verify` (unit, property and Testcontainers
integration tests), archives the jar, publishes JUnit results, builds
`laundry-backend:build-<n>` and smoke-tests `/actuator/health` in a container connected
to an ephemeral PostgreSQL 18 + PostGIS container. The local Jenkins is a
learning/demo instance (security off, root + Docker socket) on
`127.0.0.1:8081` only. Step-by-step setup and the stage explanations are in
[02-developer-workflow.md](docs/learning/02-developer-workflow.md).

> **On this machine:** the repository sits inside OneDrive, where `mvn clean` hit
> transient Windows file locks. A user-level `~/.m2/settings.xml` profile redirects the
> Maven build output outside OneDrive; nothing machine-specific is committed. A normal
> checkout writes to `backend\target\`. Details in
> [01-foundations.md, section 4.7](docs/learning/01-foundations.md#47-build-output-and-the-onedrive-override).

---

## Documentation map

| Document | What it is for |
|---|---|
| [docs/learning/README.md](docs/learning/README.md) | Index of the step-by-step learning guides, commands cheat sheet, planned steps |
| [docs/learning/01-foundations.md](docs/learning/01-foundations.md) | Step 1 explained: Maven, Spring Boot, Spring Modulith, the module map, tests |
| [docs/learning/02-developer-workflow.md](docs/learning/02-developer-workflow.md) | Step 2 explained: quality gates, Docker, Compose, bootstrap scripts, Jenkins pipeline |
| [docs/learning/03-state-machines.md](docs/learning/03-state-machines.md) | Step 3 explained: state machines, immutable aggregates, JUnit 5, property-based testing with jqwik |
| [docs/learning/04-database-and-persistence.md](docs/learning/04-database-and-persistence.md) | Step 4 explained: PostgreSQL/PostGIS, Flyway, SQL schema, constraints, partial indexes, triggers, JDBC, transactions, locks, Testcontainers, Jenkins database smoke test |
| [docs/learning/05-money-and-ledger.md](docs/learning/05-money-and-ledger.md) | Step 5 explained: BigDecimal money value objects, double-entry bookkeeping, cash-first commission receivable, versioned policy and immutable snapshots, same-transaction Spring events, deferred constraint trigger, jqwik zero-sum property tests |
| [docs/data-model.md](docs/data-model.md) | Reference for every table, constraint, trigger, index and seeded default policy |
| [docs/state-catalogue.md](docs/state-catalogue.md) | Canonical states, commands, guards and invariants for request, quotation, order, transport leg and inventory revision |
| [docs/adr/015-state-catalogue-and-pure-state-machines.md](docs/adr/015-state-catalogue-and-pure-state-machines.md) | Why the catalogue takes these positions (holds as flags, no auto-completion, adopted edges) |
| [docs/adr/016-sql-first-persistence-and-testcontainers.md](docs/adr/016-sql-first-persistence-and-testcontainers.md) | Why Spring JDBC + `JdbcClient` + Flyway + Testcontainers instead of JPA/Hibernate or an in-memory test database |
| [docs/adr/017-module-owned-tables-and-database-invariants.md](docs/adr/017-module-owned-tables-and-database-invariants.md) | Why tables are module-prefixed, cross-module references are opaque UUIDs, and invariants live in constraints and triggers |
| [docs/adr/018-exact-money-and-double-entry-ledger.md](docs/adr/018-exact-money-and-double-entry-ledger.md) | Why money is a `BigDecimal` value object, commission terms are snapshotted at order creation, cash-first books a receivable not earnings, and the ledger balance rule lives in Java and a deferred database trigger |
| [infra/README.md](infra/README.md) | Local containers: PostgreSQL/PostGIS, SeaweedFS, Mailpit, local Jenkins |
| [scripts/README.md](scripts/README.md) | What the bootstrap scripts do |
| [docs/adr/README.md](docs/adr/README.md) | What an ADR is, how we write them, index |
| [docs/adr/001-modular-monolith.md](docs/adr/001-modular-monolith.md) | Why one deployable with enforced module boundaries |
| [docs/adr/002-java-25-spring-boot-4.md](docs/adr/002-java-25-spring-boot-4.md) | Why Java 25 LTS and Spring Boot 4.2 (and not 3.5) |
| [docs/adr/012-maven-build-tool.md](docs/adr/012-maven-build-tool.md) | Why the backend uses Maven instead of the plan's Gradle tooling |
| [docs/adr/013-jenkins-ci-cd.md](docs/adr/013-jenkins-ci-cd.md) | Why CI/CD uses Jenkins with a `Jenkinsfile` instead of GitHub Actions |
| [docs/adr/014-local-object-storage-seaweedfs.md](docs/adr/014-local-object-storage-seaweedfs.md) | Why local object storage uses SeaweedFS instead of MinIO |

---

## The ground rules we build by

1. **Custody first.** Discovery, chat and payment support the custody record; they never
   replace it.
2. **One state catalogue.** State machines are pure, tested code; diagrams are generated
   from them, never hand-drawn twice.
3. **Acyclic modules.** A module talks to another only through its public package root or
   its events — never its `internal` packages or tables. `ModularityTest` enforces this.
4. **Money is exact.** No floating point. Cash first; the provider holds the cash, so the
   ledger books a commission receivable, not earnings.
5. **Never change what someone already agreed to.** Corrections are new revisions; locked
   revisions are immutable.
6. **Small steps.** Every step builds, tests, runs and is explained before the next begins.

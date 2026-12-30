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

**Full-stack implementation complete** - All backend and frontend features implemented and working.

|| Component | Status | Description |
||---|---|---|
|| **Backend API** | ✅ Complete | Spring Boot 4.2, 18 Flyway migrations, 118 tests, all CRUD endpoints implemented |
|| **Frontend Web** | ✅ Complete | Next.js 14 PWA, 18 static pages, React 18, Tailwind CSS 3.4 |
|| **Authentication** | ✅ Complete | Email/password auth, 6 roles (CUSTOMER, PROVIDER, 4 admin roles), session tokens |
|| **Provider System** | ✅ Complete | Profiles, service offerings, posts with photos, public feed, comments, stars |
|| **Client Requests** | ✅ Complete | Request creation, provider quotes, accept/decline, pickup functionality |
|| **Database** | ✅ Complete | PostgreSQL 18 + PostGIS, 50+ tables, 18 migrations |
|| **CI/CD** | ✅ Complete | Jenkins pipeline with Node.js 26.15.1, builds both backend and frontend Docker images |

### Backend Implementation (Steps 1-7)

|| Step | What was built |
||---|---|
|| 1 | Monorepo skeleton, Maven + Spring Boot 4.2 + Spring Modulith backend, 10 module placeholders with enforced boundaries |
|| 2 | Developer workflow: Spotless + Error Prone build gates, local Compose stack (PostgreSQL 18 + PostGIS, SeaweedFS S3, Mailpit), Jenkins Pipeline |
|| 3 | Canonical state catalogue and five pure Java state machines (request, quotation, order, transport leg, custody revision) |
|| 4 | Database foundation: PostgreSQL 18 + PostGIS, 18 Flyway migrations with 50+ module-prefixed tables, Spring JDBC persistence |
|| 5 | Exact money and ledger: `Money`/`CurrencyCode` value types, versioned commission policy, double-entry ledger (118 tests) |
|| 6 | Identity, security and durable events: `currentActor()` / `requireRole()`, session tokens, idempotency keys |
|| 7 | Provider registration & catalog: profiles, service offerings, quotations, order creation, custody dual-confirmation |

### Frontend Implementation (Phase 2)

|| Feature | Status |
||---|---|
|| Authentication | ✅ Login/register pages, role-based redirects, session management |
|| Provider Discovery | ✅ City search, geolocation, map view, provider cards |
|| Provider Dashboard | ✅ Profile management, post creation/editing/deletion, service offerings |
|| Public Feed | ✅ Provider announcements with photos, comments, Clean stars |
|| Client Dashboard | ✅ Request creation, my requests view, quote acceptance/decline |
|| Admin Console | ✅ Verification queue, disputes, ledger, audit log |
|| PWA Features | ✅ Manifest, service worker, icons, offline support |

The roadmap of the whole build lives in [docs/learning/README.md](docs/learning/README.md).

---

## Repository layout

```
laundry-platform/
├── backend/      Spring Boot application, one package per module   (Maven, Java 25)
├── frontend/     Next.js PWA web client                          (Next.js 14, React 18, TypeScript)
├── infra/        local Compose stack + local Jenkins              (PostgreSQL, SeaweedFS, Mailpit)
├── scripts/      bootstrap scripts
├── docs/         ADRs, learning guides, diagrams, runbooks
├── Jenkinsfile   CI/CD pipeline definition (Declarative Pipeline)
└── .env.example  names of environment variables, no values
```

---

## Quick start

Prerequisites: a JDK 25 or newer (this machine has JDK 27; the build compiles at the
Java 25 language level), Git, Docker (engine + Compose plugin), and Node.js 26+ for frontend.

Maven is **not** required on your PATH — the repository ships the Maven Wrapper
(`mvnw.cmd` on Windows, `mvnw` on macOS/Linux), which downloads and runs Maven 3.9.16
on first use.

### Start the full stack (backend + frontend)

From the repository root:

```powershell
# Start local infrastructure (PostgreSQL, SeaweedFS, Mailpit)
docker compose -f infra/compose.yaml up -d

# Build and start the backend
cd backend
.\mvnw.cmd -B clean verify
.\mvnw.cmd spring-boot:run    # starts on http://localhost:8080

# In a new terminal, build and start the frontend
cd frontend
npm ci
npm run dev                   # starts on http://localhost:3000
```

### Verify the application

Open these URLs in your browser:

- **Frontend**: http://localhost:3000
- **Backend health**: http://localhost:8080/actuator/health
- **Mailpit UI**: http://localhost:8025

Expected health response:
```json
{"groups":["liveness","readiness"],"status":"UP"}
```

### Demo accounts

The application automatically seeds demo accounts with password: `Iclean2026!`

| Account Type | Email | Role |
|--------------|-------|------|
| Client | `client@iclean.local` | CUSTOMER |
| Provider | `provider@iclean.local` | PROVIDER |
| Super Admin | `admin@iclean.local` | ADMIN_SUPER_ADMIN |
| Verifier | `verifier@iclean.local` | ADMIN_VERIFIER |
| Support | `support@iclean.local` | ADMIN_SUPPORT |
| Finance | `finance@iclean.local` | ADMIN_FINANCE |

### Stop the application

Stop the backend and frontend with `Ctrl+C` in their respective terminals.
Stop the infrastructure:
```powershell
docker compose -f infra/compose.yaml down
```

---

## Build for production

### Backend

```powershell
cd backend
.\mvnw.cmd -B clean verify
```

This produces `backend/target/laundry-backend-*.jar`.

### Frontend

```powershell
cd frontend
npm ci
npm run build
```

This produces static export in `frontend/out/`.

### Docker images

```powershell
# Build backend image
docker build -t laundry-backend backend/

# Build frontend image
docker build -t laundry-frontend frontend/
```

---

## Run the Jenkins pipeline locally

```powershell
docker compose -f infra/jenkins/compose.yaml up -d --build
# open http://localhost:8081 and create a Pipeline job from SCM:
#   repository https://github.com/chouaibbouslamti/laundry-platform.git
#   branch */main, script path Jenkinsfile (or POST infra/jenkins/job.xml)
```

`Jenkinsfile` runs:
- Backend: `./mvnw -B clean verify` (unit, property and Testcontainers integration tests)
- Frontend: `npm ci && npm run build` (static export, smoke tests)
- Archives both backend JAR and frontend static export
- Builds both `laundry-backend` and `laundry-frontend` Docker images
- Smoke-tests backend `/actuator/health` and frontend routes in containers

The local Jenkins is a learning/demo instance (security off, root + Docker socket) on
`127.0.0.1:8081` only. Step-by-step setup and the stage explanations are in
[02-developer-workflow.md](docs/learning/02-developer-workflow.md).

> **On this machine:** the repository sits inside OneDrive, where `mvn clean` hit
> transient Windows file locks. A user-level `~/.m2/settings.xml` profile redirects the
> Maven build output outside OneDrive; nothing machine-specific is committed. A normal
> checkout writes to `backend\target\`. Details in
> [01-foundations.md, section 4.7](docs/learning/01-foundations.md#47-build-output-and-the-onedrive-override).

---

## Documentation map

|| Document | What it is for |
||---|---|
|| [docs/learning/README.md](docs/learning/README.md) | Index of the step-by-step learning guides, commands cheat sheet, planned steps |
|| [docs/learning/01-foundations.md](docs/learning/01-foundations.md) | Step 1 explained: Maven, Spring Boot, Spring Modulith, the module map, tests |
|| [docs/learning/02-developer-workflow.md](docs/learning/02-developer-workflow.md) | Step 2 explained: quality gates, Docker, Compose, bootstrap scripts, Jenkins pipeline |
|| [docs/learning/03-state-machines.md](docs/learning/03-state-machines.md) | Step 3 explained: state machines, immutable aggregates, JUnit 5, property-based testing with jqwik |
|| [docs/learning/04-database-and-persistence.md](docs/learning/04-database-and-persistence.md) | Step 4 explained: PostgreSQL/PostGIS, Flyway, SQL schema, constraints, partial indexes, triggers, JDBC, transactions, locks, Testcontainers, Jenkins database smoke test |
|| [docs/learning/05-money-and-ledger.md](docs/learning/05-money-and-ledger.md) | Step 5 explained: BigDecimal money value objects, double-entry bookkeeping, cash-first commission receivable, versioned policy and immutable snapshots, same-transaction Spring events, deferred constraint trigger, jqwik zero-sum property tests |
|| [docs/data-model.md](docs/data-model.md) | Reference for every table, constraint, trigger, index and seeded default policy |
|| [docs/state-catalogue.md](docs/state-catalogue.md) | Canonical states, commands, guards and invariants for request, quotation, order, transport leg and inventory revision |
|| [docs/adr/015-state-catalogue-and-pure-state-machines.md](docs/adr/015-state-catalogue-and-pure-state-machines.md) | Why the catalogue takes these positions (holds as flags, no auto-completion, adopted edges) |
|| [docs/adr/016-sql-first-persistence-and-testcontainers.md](docs/adr/016-sql-first-persistence-and-testcontainers.md) | Why Spring JDBC + `JdbcClient` + Flyway + Testcontainers instead of JPA/Hibernate or an in-memory test database |
|| [docs/adr/017-module-owned-tables-and-database-invariants.md](docs/adr/017-module-owned-tables-and-database-invariants.md) | Why tables are module-prefixed, cross-module references are opaque UUIDs, and invariants live in constraints and triggers |
|| [docs/adr/018-exact-money-and-double-entry-ledger.md](docs/adr/018-exact-money-and-double-entry-ledger.md) | Why money is a `BigDecimal` value object, commission terms are snapshotted at order creation, cash-first books a receivable not earnings, and the ledger balance rule lives in Java and a deferred database trigger |
|| [infra/README.md](infra/README.md) | Local containers: PostgreSQL/PostGIS, SeaweedFS, Mailpit, local Jenkins |
|| [scripts/README.md](scripts/README.md) | What the bootstrap scripts do |
|| [docs/adr/README.md](docs/adr/README.md) | What an ADR is, how we write them, index |
|| [docs/adr/001-modular-monolith.md](docs/adr/001-modular-monolith.md) | Why one deployable with enforced module boundaries |
|| [docs/adr/002-java-25-spring-boot-4.md](docs/adr/002-java-25-spring-boot-4.md) | Why Java 25 LTS and Spring Boot 4.2 (and not 3.5) |
|| [docs/adr/012-maven-build-tool.md](docs/adr/012-maven-build-tool.md) | Why the backend uses Maven instead of the plan's Gradle tooling |
|| [docs/adr/013-jenkins-ci-cd.md](docs/adr/013-jenkins-ci-cd.md) | Why CI/CD uses Jenkins with a `Jenkinsfile` instead of GitHub Actions |
|| [docs/adr/014-local-object-storage-seaweedfs.md](docs/adr/014-local-object-storage-seaweedfs.md) | Why local object storage uses SeaweedFS instead of MinIO |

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

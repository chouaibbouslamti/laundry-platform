# Laundry Platform

A trust-first laundry marketplace for Morocco: customers book laundry providers, agree a
price, verify the items together, track processing and confirm the return. The product's
value is **verifiable custody** — who held which items, in what condition, from collection
to return.

This repository contains the full-stack implementation of the architecture and delivery
plan (*Laundry Marketplace: Architecture and Delivery Plan*, Dec 2026): a Spring Boot 4.2
modular-monolith backend and a Next.js 14 installable PWA frontend. Every backend step is
explained in [`docs/learning/`](docs/learning/README.md).

> The earlier `laundry-marketplace/` scaffold (Maven, Thymeleaf, MongoDB) is a separate,
> unrelated project. This repository is the clean implementation of the audited plan:
> Spring Boot 4.2, Spring Modulith, PostgreSQL 18 + PostGIS, Next.js web client, with the
> backend built by **Maven** (a deliberate switch from the plan's Gradle tooling choice —
> see [ADR 012](docs/adr/012-maven-build-tool.md)).

---

## Status

**Full-stack implementation complete through the provider-posts, client-requests/quotes
and pickup-API slices.**

| Component | Status | Description |
|---|---|---|
| **Backend API** | ✅ Complete | Spring Boot 4.2 (Java 25), 17 Flyway migrations, 57 tables, 118 tests, REST API for auth, providers, posts, requests, quotes and pickups |
| **Frontend Web** | ✅ Complete | Next.js 14 PWA with static export, 15 routes (+ 404), React 18, Tailwind CSS 3.4, Leaflet maps |
| **Authentication** | ✅ Complete | Email/password login + registration, 6 roles (`CUSTOMER`, `PROVIDER`, 4 admin roles), Bearer session tokens |
| **Provider Posts** | ✅ Complete | Provider announcements with services/prices, location, pickup flag, photos stored in PostgreSQL, comments, and Clean stars; public feed and provider profile pages |
| **Client Requests & Quotes** | ✅ Complete | Client wash requests (item count auto-switches to kg above 20), provider discovery of nearby open requests, quote submission with profile delivery pricing, client accept/decline |
| **Pickup Evidence API** | ✅ Backend API | V018 pickup records with photo evidence, client confirmation / adjustment request, provider accept/reject, admin dispute resolution (frontend pickup modals and scheduled 2-hour auto-lock still pending) |
| **Database** | ✅ Complete | PostgreSQL 18 + PostGIS, 17 Flyway migrations (V001–V018, no V012), 57 migration-created tables |
| **CI/CD** | ✅ Complete | Jenkins Declarative Pipeline with Node.js 26.15.1, backend/frontend builds, artifacts and Docker image smoke tests |

### Backend implementation

| Step | What was built |
|---|---|
| 1 | Monorepo skeleton, Maven + Spring Boot 4.2 + Spring Modulith backend, 10 module placeholders with enforced boundaries |
| 2 | Developer workflow: Spotless + Error Prone build gates, local Compose stack (PostgreSQL 18 + PostGIS, SeaweedFS S3, Mailpit), Jenkins Pipeline |
| 3 | Canonical state catalogue and five pure Java state machines (request, quotation, order, transport leg, custody revision) |
| 4 | Database foundation: PostgreSQL 18 + PostGIS, Flyway migrations with 48 baseline module tables, Spring JDBC persistence |
| 5 | Exact money and ledger: `Money`/`CurrencyCode` value types, versioned commission policy, double-entry ledger (118 tests total) |
| 6 | Identity, security and durable events: `currentActor()` / `requireRole()`, password auth, Bearer session tokens, idempotency keys, `event_publication` registry |
| 7 | Provider registration & catalog: profiles, service offerings, quotations, order creation, custody dual-confirmation |
| 8+ | Provider posts + feed (V015/V016), client requests + quotes + delivery pricing (V017), pickup evidence API (V018) |

### Frontend implementation

| Feature | Status |
|---|---|
| Authentication | ✅ Login/register pages, role-based redirects, session persistence, protected routes |
| Provider discovery | ✅ City search, geolocation, Leaflet map, provider cards and verified badges |
| Provider dashboard | ✅ Profile summary, announcements composer (photo upload, services, pickup toggle), incoming requests + quoting tab |
| Public feed | ✅ Provider announcements with photos, comments, Clean stars, pickup badge, link to provider profile |
| Provider profile | ✅ `/providers/view/?id=…` profile page with posts, verified/unverified badge, stats |
| Client requests | ✅ `/request/` request form with geocoding, my requests view, quote comparison and accept/decline |
| Admin console | ✅ Role-gated admin routes (verification, disputes, ledger, audit views) |
| PWA features | ✅ Manifest, service worker, icons, offline shell caching, static export |

The roadmap of the whole build lives in [docs/learning/README.md](docs/learning/README.md).

---

## Repository layout

```
laundry-platform/
├── backend/      Spring Boot application, one package per module   (Maven, Java 25)
├── frontend/     Next.js PWA web client                            (Next.js 14, React 18, TypeScript)
├── infra/        local Compose stack + local Jenkins               (PostgreSQL, SeaweedFS, Mailpit)
├── scripts/      bootstrap scripts
├── docs/         ADRs, learning guides, data model, state catalogue
├── Jenkinsfile   CI/CD pipeline definition (Declarative Pipeline)
└── .env.example  names of environment variables, no values
```

---

## Quick start

Prerequisites: JDK 25 or newer (the build compiles at the Java 25 language level), Git,
Docker (engine + Compose plugin), and Node.js 26+ for the frontend.

Maven is **not** required on your PATH — the repository ships the Maven Wrapper
(`mvnw.cmd` on Windows, `mvnw` on macOS/Linux), which downloads and runs Maven 3.9.16 on
first use.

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

- **Frontend**: <http://localhost:3000>
- **Backend health**: <http://localhost:8080/actuator/health>
- **Mailpit UI**: <http://localhost:8025>

Expected health response:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

### Demo accounts

The backend seeds demo accounts on startup (disable with `DEMO_SEED_ACCOUNTS=false`).
Password for all accounts: `Iclean2026!`

| Account type | Email | Role |
|---|---|---|
| Client | `client@iclean.local` | `CUSTOMER` |
| Provider | `provider@iclean.local` | `PROVIDER` |
| Super admin | `admin@iclean.local` | `ADMIN_SUPER_ADMIN` |
| Verifier | `verifier@iclean.local` | `ADMIN_VERIFIER` |
| Support | `support@iclean.local` | `ADMIN_SUPPORT` |
| Finance | `finance@iclean.local` | `ADMIN_FINANCE` |

Additional seeded provider accounts: `atlas@iclean.local`, `ocean@iclean.local`,
`rabat@iclean.local`, `marrakech@iclean.local` (all with password `Iclean2026!`).
Demo posts for these providers are seeded by `DemoPostSeeder`.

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

This produces `backend/target/laundry-backend-*.jar` and runs all 118 tests.

### Frontend

```powershell
cd frontend
npm ci
npm run build
```

This produces the static export in `frontend/out/`. Preview it locally with
`npm run preview` (serves `frontend/out/` on <http://localhost:3000>).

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

- Backend: `./mvnw -B spotless:check` and `./mvnw -B clean verify` (unit, property and
  Testcontainers integration tests; 118 tests)
- Frontend: `npm ci && npm run build` (static export smoke checks)
- Archives both the backend JAR and `frontend/out/**`
- Builds both `laundry-backend` and `laundry-frontend` Docker images
- Smoke-tests the backend `/actuator/health` against a fresh PostgreSQL container and
  checks that the expected frontend routes and PWA assets exist in the static export

The local Jenkins is a learning/demo instance (security off, root + Docker socket) on
`127.0.0.1:8081` only. Step-by-step setup and stage explanations are in
[02-developer-workflow.md](docs/learning/02-developer-workflow.md).

> **On this machine:** the repository sits inside OneDrive, where `mvn clean` hit
> transient Windows file locks. A user-level `~/.m2/settings.xml` profile redirects the
> Maven build output outside OneDrive; nothing machine-specific is committed. A normal
> checkout writes to `backend\target\`. Details in
> [01-foundations.md, section 4.7](docs/learning/01-foundations.md#47-build-output-and-the-onedrive-override).

---

## Current gaps

- Pickup frontend modals (provider submit-photos flow and client confirm/adjustment
  flow) are not wired into the dashboards yet; the REST API exists and is documented in
  [backend/README.md](backend/README.md).
- The scheduled 2-hour pickup auto-lock is a placeholder in `PickupService`; the
  `order_pickups` schema and repository method exist, but no timeout scan runs yet.
- Pickup records are not yet linked back to the high-level order / inventory creation
  flow in the booking/fulfilment modules.

---

## Documentation map

| Document | What it is for |
|---|---|
| [backend/README.md](backend/README.md) | Backend architecture, API reference, configuration, migrations, test commands |
| [frontend/README.md](frontend/README.md) | Frontend PWA routes, features, API client, build and Jenkins details |
| [PROJECT-SUMMARY.md](PROJECT-SUMMARY.md) | High-level project summary, metrics, commands and demo accounts |
| [docs/data-model.md](docs/data-model.md) | Reference for migrations, tables, constraints, triggers, indexes and seeded data |
| [docs/state-catalogue.md](docs/state-catalogue.md) | Canonical states, commands, guards and invariants for the state machines and pickup flow |
| [docs/learning/README.md](docs/learning/README.md) | Index of the step-by-step learning guides and command cheat sheet |
| [docs/learning/01-foundations.md](docs/learning/01-foundations.md) | Step 1: Maven, Spring Boot, Spring Modulith, module map, tests |
| [docs/learning/02-developer-workflow.md](docs/learning/02-developer-workflow.md) | Step 2: quality gates, Docker, Compose, bootstrap scripts, Jenkins pipeline |
| [docs/learning/03-state-machines.md](docs/learning/03-state-machines.md) | Step 3: state machines, immutable aggregates, JUnit 5, property-based tests with jqwik |
| [docs/learning/04-database-and-persistence.md](docs/learning/04-database-and-persistence.md) | Step 4: PostgreSQL/PostGIS, Flyway, SQL schema, constraints, JDBC, Testcontainers |
| [docs/learning/05-money-and-ledger.md](docs/learning/05-money-and-ledger.md) | Step 5: exact money, double-entry ledger, commission snapshots, deferred balance trigger |
| [docs/learning/07-quotation-and-order.md](docs/learning/07-quotation-and-order.md) | Step 7: provider catalog, quotation-to-order bridge, custody dual-confirmation |
| [docs/adr/README.md](docs/adr/README.md) | Architecture decision records index (ADRs 001, 002, 012–019) |
| [docs/adr/019-provider-posts-requests-and-pickup.md](docs/adr/019-provider-posts-requests-and-pickup.md) | Why posts, requests/quotes and pickup records live in the provider module with JSONB photo evidence |
| [infra/README.md](infra/README.md) | Local containers: PostgreSQL/PostGIS, SeaweedFS, Mailpit, local Jenkins |
| [scripts/README.md](scripts/README.md) | What the bootstrap scripts do |
| [packages/README.md](packages/README.md) | Shared TypeScript packages (reserved, not yet extracted) |
| [contracts/README.md](contracts/README.md) | Machine-readable API contracts status |
| [apps/README.md](apps/README.md) | Reserved apps layout vs. the current `frontend/` PWA |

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

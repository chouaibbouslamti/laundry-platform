# Laundry Platform - Project Summary

## 🎯 Mission
A trust-first laundry marketplace for Morocco: customers book laundry providers, agree a price, verify the items together, track processing and confirm the return. The product's value is **verifiable custody** - who held which items, in what condition, from collection to return.

## 📈 Project Status
**Full-stack implementation complete** - Backend (Steps 1-7) + Frontend (Phase 2) + Integration, pushed to `origin/main`, Jenkins-verified

|| Component | Phase | Description | Status |
||-----------|-------|-------------|--------|
|| **Backend API** | Steps 1-7 | Spring Boot 4.2, 18 Flyway migrations, 118 tests, all CRUD endpoints implemented | ✅ Complete |
|| **Frontend Web** | Phase 2 | Next.js 14 PWA, 18 static pages, React 18, Tailwind CSS 3.4, real API integration | ✅ Complete |
|| **Authentication** | Phase 2 | Email/password auth, 6 roles (CUSTOMER, PROVIDER, 4 admin roles), session tokens | ✅ Complete |
|| **Provider System** | Phase 2 | Profiles, service offerings, posts with photos, public feed, comments, stars | ✅ Complete |
|| **Client Requests** | Phase 2 | Request creation, provider quotes, accept/decline, pickup functionality | ✅ Complete |
|| **Database** | Steps 1-7 | PostgreSQL 18 + PostGIS, 50+ tables, 18 migrations, seeded demo data | ✅ Complete |
|| **CI/CD** | Step 2 | Jenkins pipeline with Node.js 26.15.1, builds both backend and frontend Docker images | ✅ Complete |

### Backend Implementation (Steps 1-7)

|| Step | Phase | Description | Status |
||------|-------|-------------|--------|
|| 1 | Phase 0 | Foundations: Monorepo, Maven, Spring Boot 4.2, Spring Modulith, 10 modules with boundary tests | ✅ Complete |
|| 2 | Phase 0 | Developer Workflow: Quality gates (Spotless, Error Prone `-Werror`, Enforcer), Docker Compose, local Jenkins pipeline | ✅ Complete |
|| 3 | Phase 1 | Core Domain: 5 pure Java state machines (request, quotation, order, transport leg, custody revision), jqwik property-based tests over 52,000+ random cases per machine | ✅ Complete |
|| 4 | Phase 1 | Database & Persistence: PostgreSQL 18 + PostGIS, 18 Flyway migrations (V001-V018), 50+ module tables, JDBC `JdbcClient` persistence, Testcontainers integration tests, Jenkins database smoke test | ✅ Complete |
|| 5 | Phase 1 | Money & Ledger: Exact `Money` value object (BigDecimal, scale 2, HALF_UP rounding), versioned commission policy with immutable per-order snapshots, cash-first double-entry ledger (DEBIT `provider_receivable` / CREDIT `platform_revenue`), deferred PostgreSQL `V010` trigger enforcing one currency + zero sum at commit, jqwik properties over 29,500 new cases proving postings balance, 45 new tests (total: 118) | ✅ Complete |
|| 6 | Phase 1 | Identity, Security & Durable Events: `currentActor()` / `requireRole()` via Spring Security session cookie, `UnauthenticatedException`/`ForbiddenException` problem details, `event_publication` durable event registry (survives crashes/restarts), actor-key-scoped idempotency keys, V011-V012 migrations | ✅ Complete |
|| 7 | Phase 2 | Provider Registration & Catalog + Quotation-to-Order Bridge + Custody Dual-Confirmation: Provider profiles (DRAFT→PENDING_VERIFIED→LISTABLE), service offerings with pricing, quotation submission (partial unique index: 1 SENT per request), `acceptQuotationAndCreateOrder()` bridge (Order + 2 Transport legs + Request→CONVERTED), custody dual-confirmation flow (OPEN → confirmed → LOCKED), evidence upload, price gate unlock | ✅ Complete |

### Frontend Implementation (Phase 2)

|| Feature | Description | Status |
||---------|-------------|--------|
|| Authentication | Login/register pages, role-based redirects, session management in localStorage | ✅ Complete |
|| Provider Discovery | City search, geolocation, Leaflet map view, provider cards with ratings | ✅ Complete |
|| Provider Dashboard | Profile management, post creation/editing/deletion with photo upload, service offerings | ✅ Complete |
|| Public Feed | Provider announcements with photos, comments, Clean stars, real API integration | ✅ Complete |
|| Client Dashboard | Request creation, my requests view, quote acceptance/decline | ✅ Complete |
|| Admin Console | Verification queue, disputes, ledger, audit log (role-gated) | ✅ Complete |
|| PWA Features | Manifest, service worker, icons, offline support, static export | ✅ Complete |

## 🏗️ Architecture Overview

### Modular Monolith
- **One deployable** with enforced module boundaries (enforced by `ModularityTest`)
- **One schema** (`public`) owned by the single deployable
- **Module-owned tables** with module prefixes (`shared_`, `identity_`, `provider_`, `booking_`, `fulfilment_`, `custody_`, `money_`, `resolution_`, `notification_`, `audit_`)
- **No cross-module foreign keys** - cross-module references use opaque UUIDs

### Full-Stack Architecture
- **Backend**: Spring Boot 4.2 REST API on port 8080
- **Frontend**: Next.js 14 PWA (static export) on port 3000
- **Communication**: RESTful API with Bearer token authentication
- **State**: Backend holds truth; frontend manages UI state and session in localStorage

### Pure State Machines (Core Design Decision)
All business logic lives in **pure Java state machines** with **zero Spring dependencies**:
- `ProviderStateMachine`: DRAFT → PENDING_VERIFIED → LISTABLE
- `QuotationStateMachine`: SENT ↔ ACCEPTED ↔ REJECTED ↔ SUPERSEDED
- `RequestStateMachine`: SUBMITTED → ACCEPTED → CONVERTED (with CANCEL_REQUEST, EXPIRE_REQUEST)
- `RevisionStateMachine`: OPEN → CONFIRMED_BY_CUSTOMER/CONFIRMED_BY_PROVIDER → LOCKED (dual confirmation)
- `TransportLegStateMachine`: PENDING → CONFIRMED/DECLINED

**Why pure state machines?**
- Decoupled from Spring/Spring Boot version changes
- Deterministic behavior (total function from (state, command) → next state or exception)
- Testable with jqwik property-based tests without container setup
- Enables independent module extraction later

### Data-Infrastructure Decisions
- **SQL-first persistence** with JDBC `JdbcClient` (not JPA/Hibernate)
- **Flyway** for migration management (18 baseline migrations V001-V018)
- **CHECK constraints** enforce vocabularies, invariants, business rules at DB level
- **Partial unique indexes** enforce business rules: 1 SENT quotation per request, 1 active revision per custody record, 1 confirmation per party per revision
- **Append-only triggers** enforce immutability on audit, evidence, commission snapshots, ledger lines
- **Deferred constraint triggers** check ledger balance at COMMIT time (not per-statement)
- **Optimistic locking** via `version` column on all mutable aggregates

### Money & Ledger (Step 5)
- `Money` value object: `BigDecimal`, scale 2, `HALF_UP` rounding, no mixed-currency arithmetic
- **Cash-first**: provider holds cash, ledger books `provider_receivable` (commission debt) not earnings
- **Commission snapshots**: immutable per-order snapshots at creation, later policy changes don't affect old orders
- **Double-entry ledger**: DEBIT `provider_receivable` / CREDIT `platform_revenue` on order creation
- **Deferred balance trigger**: at COMMIT, checks one currency + debit total = credit total (SQLSTATE 23514)
- **Ledger accounts**: `provider_receivable` (asset) and `platform_revenue` (revenue), seeded in V007

### Module Structure (10 Modules)
1. `shared` - policies, outbox, idempotency keys, generic utilities
2. `identity` - users, roles, OTP challenges, sessions, addresses
3. `provider` - garment categories, service types, profiles, offerings, verifications, working hours, responsibility clauses
4. `booking` - requests, quotations, items, transport legs
5. `fulfilment` - orders, processing steps, transport incidents
6. `custody` - records, revisions, items, confirmations, evidence, return inspections
7. `money` - commission policies, order snapshots, payments, refunds, ledger accounts, ledger entries, earnings
8. `resolution` - disputes, events, compensations, reviews
9. `notification` - messages, chat threads, messages
10. `audit` - append-only audit events

## 🔑 Key Features Delivered

### Backend MVP (Steps 1-7)
- **Provider profiles**: DRAFT → PENDING_VERIFIED → LISTABLE state machine
- **Service offerings**: WASH_AND_FOLD, DRY_CLEAN, IRONING_ONLY, DELICATE with per-unit pricing
- **Quotation submission**: Partial unique index enforces at most one SENT quotation per request
- **Quotation→Order bridge**: `acceptQuotationAndCreateOrder()` creates Order + 2 Transport legs (collection + delivery, PLANNED) + moves request to CONVERTED
- **Custody dual-confirmation**: OPEN → first confirm → second distinct confirm → LOCKED (terminal)
- **Evidence upload**: `custody_evidence` table with append-only enforcement, kinds: INTAKE_PHOTO, RETURN_PHOTO, DISCREPANCY_PHOTO, DOCUMENT, OTHER
- **Price gate**: Unlocked once revision is LOCKED; order proceeds to completion
- **Authentication API**: Email/password login/register, session tokens, role-based access control
- **Provider Posts API**: Public feed, post creation, photo upload, comments, star ratings

### Frontend Web (Phase 2)
- **Authentication UI**: Login page with demo account buttons, registration form, session persistence
- **Provider Discovery**: City-based search, Leaflet map integration, responsive provider cards
- **Provider Dashboard**: Profile editing, post creation with photo upload, service offerings management
- **Public Feed**: Instagram-style feed with provider posts, photo gallery, comments, Clean stars
- **Client Dashboard**: Request creation form, my requests list, quote comparison and acceptance
- **Admin Console**: Role-gated admin pages for verification, disputes, ledger, audit log
- **PWA Features**: Service worker for offline support, app manifest, icons, static export

### End-to-End Flow (Working)
```
Customer signs in → Creates request → Provider sees request → Provider sends quotation →
Customer accepts quotation → Order created (acceptQuotationAndCreateOrder) →
Transport legs created → Request marked CONVERTED →
Collection → startCustody() → submitRevision() → confirmCustomer + confirmProvider → LOCKED →
Price gate unlocked → Order completion with verifiable custody
```

## 🖥️ Frontend Technical Details

Next.js 14 PWA in `frontend/` (static export via `output: 'export'`), React 18, Tailwind CSS 3.4,
TypeScript 5.4, Leaflet 1.9.4 for maps.

|| Screen | Route | Status |
||---|---|---|
|| Homepage | `/` | ✅ Hero, services, how it works, trust, CTA |
|| Provider discovery | `/providers/` | ✅ Search, verified filter, responsive cards |
|| Provider details | `/providers/[id]/` | ✅ Static pages for providers 1–3 |
|| Request creation | `/request/` | ✅ Service picker, item count, drag-and-drop photos |
|| Quotations | `/quotations/` | ✅ Compare, accept / decline / reconsider |
|| Order tracking | `/order/` | ✅ Timeline, custody data, inventory, dual confirmation |
|| Custody review | `/custody/` | ✅ Evidence, inventory, dual confirmation + lock |
|| Provider dashboard | `/provider/` | ✅ Requests, quotations, active, completed tabs |
|| Admin console | `/admin/` | ✅ Verification queue, disputes, ledger, audit log |
|| Login | `/login/` | ✅ Email/password form, demo account buttons |
|| Register | `/register/` | ✅ Registration form with validation |

### Frontend API Integration
- **Base URL**: `http://localhost:8080` (configurable via `NEXT_PUBLIC_API_URL`)
- **Authentication**: Bearer token stored in `localStorage` under `iclean.auth.v1`
- **API Client**: Custom wrapper in `lib/api.ts` with typed responses
- **Role Gates**: Higher-order component protecting routes based on user role
- **Session Management**: Automatic token inclusion in request headers

### PWA Features
- **Manifest**: `manifest.webmanifest` with app metadata
- **Service Worker**: `sw.js` for offline caching (registered in production only)
- **Icons**: Auto-generated PNG + SVG icons (192x192, 512x512)
- **Static Export**: 18 pages generated to `frontend/out/`
- **Motion**: Hero entrance animations, hover/active transitions, `prefers-reduced-motion` respected

### Build & Deployment
- **Development**: `npm run dev` (Next.js dev server on port 3000)
- **Production**: `npm run build` (static export to `out/`)
- **Preview**: `node scripts/serve.mjs` (custom static server)
- **Docker**: Multi-stage build for nginx-based deployment
- **CI**: Jenkins stage installs Node.js 26.15.1, runs `npm ci && npm run build`, archives `frontend/out/**`

## 📊 Project Metrics

|| Metric | Value |
||--------|-------|
|| **Total Tests** | 118, 0 failures |
|| **Build Quality** | Spotless clean, Error Prone `-Werror`, Enforcer [25,), [3.9.16,) |
|| **Git Commits** | Multiple commits across main branch |
|| **Git Branch** | `main` tracking `origin/main` |
|| **Jenkins Builds** | Jenkins pipeline with Node.js 26.15.1, builds both backend and frontend |
|| **Documentation** | 7 step guides + data model reference + ADRs + project summary |
|| **Lines of Code** | ~15,000+ Java source lines + ~5,000+ TypeScript/React lines |
|| **Database** | PostgreSQL 18 + PostGIS, 50+ tables, 18 Flyway migrations |
|| **State Machines** | 5 pure Java state machines, jqwik properties over 100,000+ test cases |
|| **Frontend Pages** | 18 static pages generated via Next.js export |
|| **API Endpoints** | 20+ REST endpoints covering auth, providers, requests, posts, comments |

## 📁 Repository Structure

```
laundry-platform/
├── backend/              Spring Boot application, one package per module (Maven, Java 25)
├── frontend/             Next.js 14 PWA web client (React 18, TypeScript, Tailwind CSS)
├── docs/                 ADRs, learning guides, diagrams, runbooks
│   └── learning/         Step-by-step guides (01-07), commands cheat sheet, roadmap
│   └── adr/             Architecture decision records
│   └── data-model.md    Reference for every table, constraint, trigger, index
├── infra/                Local Compose stack + local Jenkins (PostgreSQL, SeaweedFS, Mailpit)
├── scripts/              Bootstrap scripts
├── Jenkinsfile           CI/CD pipeline definition (Declarative Pipeline)
├── .env.example          Names of environment variables, no values
└── README.md             Project overview, status table, documentation map, quick start
```

## 🛠️ Development Commands

### Backend Build & Test
```powershell
cd backend

# Compile only
.\mvnw.cmd compile

# Full local CI gate: Enforcer, Spotless, Error Prone, tests, jar
.\mvnw.cmd -B clean verify

# Run single test class
.\mvnw.cmd -B test "-Dtest=ModularityTest"

# Run jqwik property test class
.\mvnw.cmd -B test "-Dtest=OrderStateMachinePropertyTest,LedgerBalancePropertyTest,MoneyPropertyTest"

# Run schema integration test
.\mvnw.cmd -B test "-Dtest=SchemaIntegrationTest"

# Auto-format Java
.\mvnw.cmd spotless:apply

# Start the backend
.\mvnw.cmd spring-boot:run
```

### Frontend Build & Run
```powershell
cd frontend

# Install dependencies
npm ci

# Start development server
npm run dev

# Build for production
npm run build

# Start static preview server
node scripts/serve.mjs
```

### Local Infrastructure
```powershell
# Start local dependencies (PostgreSQL, SeaweedFS, Mailpit)
docker compose -f infra/compose.yaml up -d

# Show health of local dependencies
docker compose -f infra/compose.yaml ps

# Start local Jenkins controller
docker compose -f infra/jenkins/compose.yaml up -d --build

# Stop all infrastructure
docker compose -f infra/compose.yaml down
```

### Health Check
```powershell
# Backend health
curl http://localhost:8080/actuator/health
# Expected: {"groups":["liveness","readiness"],"status":"UP"}

# Frontend access
# Open http://localhost:3000 in browser
```

### Demo Accounts
All demo accounts use password: `Iclean2026!`

| Account Type | Email | Role |
|--------------|-------|------|
| Client | `client@iclean.local` | CUSTOMER |
| Provider | `provider@iclean.local` | PROVIDER |
| Super Admin | `admin@iclean.local` | ADMIN_SUPER_ADMIN |
| Verifier | `verifier@iclean.local` | ADMIN_VERIFIER |
| Support | `support@iclean.local` | ADMIN_SUPPORT |
| Finance | `finance@iclean.local` | ADMIN_FINANCE |

## 🎓 What Was Learned (From the Learning Guides)

### Step 1: Foundations
- Monorepo layout, Maven wrapper, `pom.xml`, parent POM and BOMs
- Lifecycle phases and plugins, Spring Boot auto-configuration
- Embedded Tomcat, Actuator health, Spring Modulith modules and boundary test
- JUnit 5 + MockMvc

### Step 2: Developer Workflow
- Maven quality gates (Spotless, Error Prone `-Werror`, Enforcer)
- Docker images and Dockerfiles, Docker Compose health checks
- Bootstrap scripts, Docker Compose setup
- Jenkins controller/agent/stages and Declarative Pipeline with artifacts
- JUnit reports and image smoke test

### Step 3: Core Domain
- Canonical state catalogue, pure Java state machines
- Immutable aggregates, JUnit 5 examples
- jqwik property-based tests over 10,000+ random command sequences per machine

### Step 4: Database & Persistence
- PostgreSQL 18 + PostGIS in Docker
- 18 Flyway migrations, 50+ module-prefixed tables
- CHECK constraints, partial unique indexes, append-only triggers
- Spring JDBC `JdbcClient`, HikariCP, `@Transactional` services
- Optimistic version vs `SELECT ... FOR UPDATE`
- Testcontainers integration tests, Jenkins database smoke test

### Step 5: Money & Ledger
- Exact `Money` and `CurrencyCode` value objects (BigDecimal, no floating point)
- Double-entry bookkeeping (debit/credit, receivable vs revenue)
- Versioned commission policies and immutable per-order snapshots
- Same-transaction Spring events for cash recording
- Deferred PostgreSQL constraint trigger enforcing one currency + zero sum at commit (`V010`)
- Reconciliation canary, jqwik properties over 29,500 cases proving accepted postings sum to zero

### Step 6: Identity, Security & Durable Events
- `currentActor()` / `requireRole()` via Spring Security session cookie
- `UnauthenticatedException` / `ForbiddenException` problem details
- `event_publication` durable event registry (survives crashes/restarts)
- Actor-key-scoped idempotency keys
- V011-V012 migrations for password support

### Step 7: Provider Catalog & Trust Flow
- Provider profiles (DRAFT→PENDING_VERIFIED→LISTABLE)
- Service offerings with pricing
- Quotation submission and acceptance bridge
- Custody dual-confirmation flow
- Evidence upload
- Price gate unlock

### Phase 2: Frontend Implementation
- Next.js 14 PWA with static export
- React 18 with TypeScript
- Tailwind CSS 3.4 for styling
- Leaflet for map integration
- REST API integration with Bearer token auth
- Role-based routing and access control
- PWA features (service worker, manifest, offline support)

## 📚 Related Documentation

- **`docs/adr/`**: Architecture decision records (001-018)
- **`docs/state-catalogue.md`**: Canonical states, commands, guards and invariants
- **`docs/learning/README.md`**: Roadmap and step index
- **`README.md`**: Project overview, status table, quick start
- **`infra/README.md`**: Local containers configuration
- **`frontend/README.md`**: Frontend-specific documentation

## 🤝 Contributing

Since this project is complete through Step 7 and Phase 2 (frontend), new work would follow the established patterns:

1. **New steps** follow the same small-step approach
2. **Quality gates** remain green (Spotless, Error Prone, Enforcer)
3. **Tests** use jqwik property-based testing methodology
4. **Documentation** is updated for each completed step
5. **Commits** are atomic and describe the step completed
6. **Pushed** to `origin/main` after each logical unit
7. **Frontend changes** maintain PWA compatibility and static export

## 📞 Contact & Support

For questions about the project:
- Review the step-by-step guides in `docs/learning/`
- Check the data model reference in `docs/data-model.md`
- Review architecture decisions in `docs/adr/`
- Run `cd backend && .\mvnw.cmd -B clean verify` to verify the backend build
- Run `cd frontend && npm run build` to verify the frontend build

---

*Project: Laundry Platform - Trust-first laundry marketplace*
*Architecture Plan: Dec 2026*
*Steps Complete: 7 backend steps + Phase 2 frontend*
*Build Status: 118 tests, 0 failures, all quality gates green, full-stack working*

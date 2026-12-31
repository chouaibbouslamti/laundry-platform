# Laundry Platform — Project Summary

## Mission

A trust-first laundry marketplace for Morocco: customers book laundry providers, agree a
price, verify the items together, track processing and confirm the return. The product's
value is **verifiable custody** — who held which items, in what condition, from collection
to return.

## Project status

**Full-stack implementation complete** — backend Steps 1–7 plus the provider-posts,
client-requests/quotes and pickup-API slices, and the Phase 2 Next.js PWA frontend. The
current work lives on `main` and matches the remote `origin/main`.

| Component | Phase | Description | Status |
|---|---|---|---|
| **Backend API** | Steps 1–7 + extensions | Spring Boot 4.2 (Java 25), 17 Flyway migrations, 57 tables, 118 tests, REST API for auth, providers, posts, requests, quotes and pickups | ✅ Complete |
| **Frontend Web** | Phase 2 | Next.js 14 PWA, static export, 15 routes (+ 404), React 18, Tailwind CSS 3.4, real API integration | ✅ Complete |
| **Authentication** | Phase 2 | Email/password auth, 6 roles (`CUSTOMER`, `PROVIDER`, 4 admin roles), Bearer session tokens | ✅ Complete |
| **Provider System** | Phase 2 | Profiles, service offerings, posts with photos, public feed, comments, Clean stars, provider profile pages | ✅ Complete |
| **Client Requests** | Phase 2 | Request creation, provider nearby-request discovery, quotes with delivery pricing, accept/decline | ✅ Complete |
| **Pickup API** | Extension | Photo-evidence pickup records, client confirm / request adjustment, provider accept/reject, admin dispute resolution | ✅ Backend API (UI + auto-lock pending) |
| **Database** | Steps 1–7 + extensions | PostgreSQL 18 + PostGIS, 17 migrations (V001–V018, no V012), 57 migration-created tables, seeded demo data | ✅ Complete |
| **CI/CD** | Step 2 | Jenkins Pipeline with Node.js 26.15.1, builds backend and frontend, archives artifacts, builds Docker images, smoke-tests both | ✅ Complete |

### Backend implementation

| Step | Phase | Description | Status |
|---|---|---|---|
| 1 | Phase 0 | Foundations: monorepo, Maven, Spring Boot 4.2, Spring Modulith, 10 modules with boundary tests | ✅ Complete |
| 2 | Phase 0 | Developer workflow: quality gates (Spotless, Error Prone `-Werror`, Enforcer), Docker Compose, local Jenkins pipeline | ✅ Complete |
| 3 | Phase 1 | Core domain: 5 pure Java state machines (request, quotation, order, transport leg, custody revision) with jqwik property tests | ✅ Complete |
| 4 | Phase 1 | Database & persistence: PostgreSQL 18 + PostGIS, baseline migrations with 48 module tables, JDBC `JdbcClient`, Testcontainers integration tests, Jenkins database smoke test | ✅ Complete |
| 5 | Phase 1 | Money & ledger: exact `Money` value object, versioned commission policy with immutable per-order snapshots, cash-first double-entry ledger, deferred balance trigger, 45 new tests (total 118) | ✅ Complete |
| 6 | Phase 1 | Identity, security & durable events: password auth, Bearer session tokens, `currentActor()` / `requireRole()`, JSON error shape, `event_publication` registry, actor-scoped idempotency keys (V011, V013, V014) | ✅ Complete |
| 7 | Phase 2 | Provider registration & catalog + quotation-to-order bridge + custody dual-confirmation | ✅ Complete |
| 8 | Extension | Provider posts + public feed + comments + Clean stars (V015, V016) | ✅ Complete |
| 9 | Extension | Client requests + provider quotes + delivery pricing (V017) | ✅ Complete |
| 10 | Extension | Pickup evidence records and confirmation workflow API (V018) | ✅ Backend API complete |

### Frontend implementation

| Feature | Description | Status |
|---|---|---|
| Authentication | Login/register pages, role-based redirects, session persistence in `localStorage` (`iclean.auth.v1`) | ✅ Complete |
| Provider discovery | City search, geolocation, Leaflet map view, provider cards with verified badges | ✅ Complete |
| Provider dashboard | Profile summary, announcement composer/editor with photo upload, services/prices/pickup toggle, incoming requests and quoting tab | ✅ Complete |
| Public feed | Provider announcements with photos, comments, Clean stars, pickup badge, real API integration | ✅ Complete |
| Provider profile | `/providers/view/?id=…` page with profile details, verified/unverified badge, posts | ✅ Complete |
| Client requests | Request creation form (auto-switches to kg above 20 items), my requests view, quote comparison, accept/decline | ✅ Complete |
| Admin console | Role-gated verification, disputes, ledger and audit views | ✅ Complete |
| Pickup UI | Provider photo-evidence modal and client confirm/adjustment modal | ⏳ Pending (API only) |
| PWA features | Manifest, service worker, icons, offline shell caching, static export | ✅ Complete |

## Architecture overview

### Modular monolith

- **One deployable** with enforced module boundaries (enforced by `ModularityTest`)
- **One schema** (`public`) owned by the single deployable
- **Module-owned tables** with module prefixes (`shared_`, `identity_`, `provider_`,
  `booking_`, `fulfilment_`, `custody_`, `money_`, `resolution_`, `notification_`,
  `audit_`) — the newer extension tables (`provider_posts`, `provider_post_*`,
  `client_requests`, `client_request_quotes`, `order_pickups`) live in the provider module
- **No cross-module foreign keys** — cross-module references use opaque UUIDs

### Full-stack architecture

- **Backend**: Spring Boot 4.2 REST API on port 8080 (Spring Modulith + Spring JDBC)
- **Frontend**: Next.js 14 PWA (static export) on port 3000
- **Communication**: RESTful API with Bearer token authentication
- **State**: backend holds the truth; frontend stores session in `localStorage` and keeps
  server data in React state

### Pure state machines

All core business rules live in **pure Java state machines** with no Spring dependencies:

- `ProviderStateMachine`: DRAFT → PENDING_VERIFIED → LISTABLE (catalog lifecycle)
- `QuotationStateMachine`: SENT ↔ ACCEPTED ↔ REJECTED ↔ SUPERSEDED
- `RequestStateMachine`: SUBMITTED → ACCEPTED → CONVERTED (with CANCEL_REQUEST, EXPIRE_REQUEST)
- `RevisionStateMachine`: OPEN → CONFIRMED_BY_CUSTOMER/CONFIRMED_BY_PROVIDER → LOCKED (dual confirmation)
- `TransportLegStateMachine`: PLANNED → SCHEDULED → EN_ROUTE → ARRIVED → DONE / FAILED / CANCELLED
- `OrderStateMachine`: 12 canonical order states with separate hold, payment status and processing progress

### Data and infrastructure decisions

- **SQL-first persistence** with JDBC `JdbcClient` (not JPA/Hibernate)
- **Flyway** for migrations (17 files, V001–V018 with no V012)
- **CHECK constraints** enforce vocabularies and invariants in the database
- **Partial unique indexes** enforce business rules (`booking_quotations_one_sent_per_request`, active custody revisions, one confirmation per party)
- **Append-only triggers** protect audit, evidence, commission snapshots and ledger lines
- **Deferred constraint trigger** checks ledger balance at `COMMIT` (V010)
- **Optimistic locking** via `version` columns on mutable aggregates
- **Photos in PostgreSQL** for provider posts (`provider_post_images` bytea, JPEG/PNG/WebP, max 3 MB each) and JSONB photo metadata for pickups

### Money and ledger (Step 5)

- `Money` value object: `BigDecimal`, scale 2, `HALF_UP` rounding, no mixed-currency arithmetic
- **Cash-first**: provider holds cash; the ledger books `provider_receivable` (commission debt), not earnings
- **Commission snapshots**: immutable per-order snapshots at creation; later policy changes don't affect old orders
- **Double-entry ledger**: DEBIT `provider_receivable` / CREDIT `platform_revenue` on order creation
- **Deferred balance trigger**: at `COMMIT`, checks one currency and debit total = credit total
- **Ledger accounts**: `provider_receivable` (asset) and `platform_revenue` (revenue), seeded in V007

### Module structure (10 modules)

1. `shared` — policies, outbox, idempotency keys, generic utilities, security/web config
2. `identity` — users, roles, OTP challenges, sessions, addresses, auth endpoints
3. `provider` — profiles, offerings, posts, comments, stars, requests, quotes, pickups
4. `booking` — requests, quotations, items, transport legs
5. `fulfilment` — orders, processing steps, transport incidents
6. `custody` — records, revisions, items, confirmations, evidence, return inspections
7. `money` — commission policies, snapshots, payments, refunds, ledger accounts and entries, earnings
8. `resolution` — disputes, events, compensations, reviews
9. `notification` — message and chat tables
10. `audit` — append-only audit events

## Key features delivered

### Backend

- **Authentication API**: email/password login/register/logout/me, Bearer session tokens, 6 roles, demo account seeding
- **Provider discovery API**: provider search with city, proximity and radius filters; public profile and cities list
- **Provider Posts API**: public feed, provider post CRUD with multipart photo upload, comments (create/list/delete with ownership), Clean star/unstar, pickup flag, verified badge from `provider_profiles.status`
- **Client Requests API**: create request, list my requests, get request, accept/decline quote; item count + unit (`PIECE`/`KG`), budget, pickup location/coordinates, ready-by date
- **Provider Quotes API**: list nearby open requests (distance-ordered when coordinates supplied), submit one quote per provider/request with delivery price resolved from the provider profile
- **Pickup API (V018)**: provider submit pickup with count/photos/optional damage evidence, client confirm or request adjustment, provider accept/reject adjustment, platform admin dispute resolution, pickup lists for provider/client
- **Custody dual-confirmation**: OPEN → first confirm → second distinct confirm → LOCKED (terminal)
- **Quotation-to-order bridge**: `acceptQuotationAndCreateOrder()` creates Order + 2 Transport legs and marks request `CONVERTED`
- **Money**: exact value objects, commission snapshots, cash recording, ledger postings with balance guard
- **Database schema**: 17 migrations creating 57 tables with checks, indexes, append-only and immutability triggers

### Frontend

- **Authentication UI**: login with demo account buttons, registration form, session persistence and validation via `/api/auth/me`
- **Provider discovery**: city search, Leaflet map, responsive cards with verified badges and "View profile"
- **Provider dashboard** (`/provider/`): announcements tab (composer/editor modal with photo upload, services/prices, pickup toggle, delete) and requests tab (nearby request list + quote modal)
- **Public feed** (`/feed/`): provider announcements with photo gallery, comments, Clean stars, pickup badge, link to provider profile
- **Provider profile** (`/providers/view/`): profile details, verified/unverified badge, stats, posts
- **Client requests** (`/request/`): request form with geocoding and item-count unit auto-switch, my requests with quote comparison and accept/decline
- **Admin console** (`/admin/`): role-gated admin views
- **PWA**: manifest, service worker (`laundry-platform-v5`), icons, static export

### End-to-end flow (working)

```
Client signs in → creates request (/request/) → Provider sees nearby open requests
(/provider/ → Requests tab) → Provider submits quote → Client reviews quotes in My Requests →
Client accepts quote → request status ACCEPTED and other pending quotes WITHDRAWN →
(Pickup API) Provider submits pickup count + photos → Client confirms (LOCKED) or requests
adjustment (ADJUSTMENT_REQUESTED) → Provider accepts (LOCKED) or rejects (DISPUTED) →
Admin resolves dispute (LOCKED)
```

## Frontend technical details

Next.js 14 PWA in `frontend/` (static export via `output: 'export'`), React 18, Tailwind CSS 3.4,
TypeScript 5.4, Leaflet 1.9.4 for maps.

| Screen | Route | Access | Status |
|---|---|---|---|
| Homepage | `/` | Public | ✅ Hero, services, how it works, trust, CTA |
| Public feed | `/feed/` | Public | ✅ Posts, photos, comments, Clean stars, pickup badge |
| Provider discovery | `/providers/` | Public | ✅ Search, verified filter, map, cards |
| Provider details | `/providers/[id]/` | Public | ✅ Static pages for providers 1–3 |
| Provider profile | `/providers/view/` | Public | ✅ Posts and profile for any provider id |
| Client requests | `/request/` | CUSTOMER | ✅ Request form, my requests, quotes |
| Quotations | `/quotations/` | CUSTOMER | ✅ Compare, accept / decline / reconsider |
| Order tracking | `/order/` | CUSTOMER | ✅ Timeline, custody data, inventory |
| Custody review | `/custody/` | CUSTOMER | ✅ Evidence, inventory, dual confirmation |
| Provider dashboard | `/provider/` | PROVIDER | ✅ Announcements tab, requests + quote tab |
| Admin console | `/admin/` | Admin roles | ✅ Verification, disputes, ledger, audit |
| Login | `/login/` | Public | ✅ Email/password, demo account buttons |
| Register | `/register/` | Public | ✅ Registration form with validation |

### Frontend API integration

- **Base URL**: `http://localhost:8080` (configurable via `NEXT_PUBLIC_API_URL`)
- **Authentication**: Bearer token stored in `localStorage` under `iclean.auth.v1`
- **API client**: custom typed wrapper in `lib/api.ts` with `ApiError`
- **Role gates**: `RoleGate` component protecting routes based on user role
- **Session management**: automatic `Authorization: Bearer <token>` header injection

### PWA features

- **Manifest**: `public/manifest.webmanifest` with app metadata and icons
- **Service worker**: `public/sw.js` caches app shell assets (`laundry-platform-v5`)
- **Icons**: PNG + SVG icons incl. 192×192 and 512×512
- **Static export**: 15 routes (+ 404 page) generated to `frontend/out/`
- **Motion**: hero entrance animations, hover/active transitions, `prefers-reduced-motion` respected

### Build and deployment

- **Development**: `npm run dev` (Next.js dev server on port 3000)
- **Production**: `npm run build` (static export to `out/`)
- **Preview**: `npm run preview` / `node scripts/serve.mjs`
- **Docker**: multi-stage build for nginx-based static deployment
- **CI**: Jenkins installs Node.js 26.15.1, runs `npm ci && npm run build`, archives `frontend/out/**`

## Project metrics

| Metric | Value |
|---|---|
| **Total tests** | 118, 0 failures |
| **Build quality** | Spotless clean, Error Prone `-Werror`, Enforcer [25,), [3.9.16,) |
| **Git branch** | `main` tracking `origin/main` |
| **Jenkins** | Pipeline with Node.js 26.15.1; backend + frontend builds, artifacts and Docker image smoke tests |
| **Documentation** | Learning guides, ADRs (001, 002, 012–019), data-model reference, state catalogue, backend/frontend READMEs |
| **Database** | PostgreSQL 18 + PostGIS, 17 Flyway migrations, 57 migration-created tables |
| **State machines** | 5 pure Java state machines with jqwik property tests |
| **Frontend pages** | 15 routes (+ 404) exported via Next.js static export |
| **API endpoints** | Auth (4), providers/feed/posts (13), provider dashboard posts (5), client requests (5), provider quotes (2), pickups (7) |

## Repository structure

```
laundry-platform/
├── backend/              Spring Boot application, one package per module (Maven, Java 25)
│   └── README.md         Backend architecture, API reference, configuration, testing
├── frontend/             Next.js 14 PWA web client (React 18, TypeScript, Tailwind CSS)
│   └── README.md         Frontend routes, features, API client, PWA, Jenkins details
├── docs/                 ADRs, learning guides, state catalogue, data model
│   ├── learning/         Step-by-step guides (01–07), roadmap and commands
│   ├── adr/              Architecture decision records (001, 002, 012–019)
│   └── data-model.md     Reference for migrations, tables, constraints, triggers, indexes
├── infra/                Local Compose stack + local Jenkins (PostgreSQL, SeaweedFS, Mailpit)
├── scripts/              Bootstrap scripts
├── Jenkinsfile           CI/CD pipeline definition (Declarative Pipeline)
├── .env.example          Names of environment variables, no values
├── PROJECT-SUMMARY.md    This summary
└── README.md             Project overview, status table, documentation map, quick start
```

## Development commands

### Backend build and test

```powershell
cd backend

# Compile only
.\mvnw.cmd compile

# Full local CI gate: Enforcer, Spotless, Error Prone, tests, jar
.\mvnw.cmd -B clean verify

# Run single test class
.\mvnw.cmd -B test "-Dtest=ModularityTest"

# Run schema integration test (Testcontainers / Docker required)
.\mvnw.cmd -B test "-Dtest=SchemaIntegrationTest"

# Auto-format Java
.\mvnw.cmd spotless:apply

# Start the backend
.\mvnw.cmd spring-boot:run
```

### Frontend build and run

```powershell
cd frontend

# Install dependencies
npm ci

# Start development server
npm run dev

# Build for production (static export to out/)
npm run build

# Start static preview server on port 3000
npm run preview
```

### Local infrastructure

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

### Health check

```powershell
# Backend health
curl http://localhost:8080/actuator/health
# Expected: {"groups":["liveness","readiness"],"status":"UP"}

# Frontend: open http://localhost:3000 in a browser
```

### Demo accounts

All demo accounts use password: `Iclean2026!`

| Account type | Email | Role |
|---|---|---|
| Client | `client@iclean.local` | `CUSTOMER` |
| Provider | `provider@iclean.local` | `PROVIDER` |
| Super admin | `admin@iclean.local` | `ADMIN_SUPER_ADMIN` |
| Verifier | `verifier@iclean.local` | `ADMIN_VERIFIER` |
| Support | `support@iclean.local` | `ADMIN_SUPPORT` |
| Finance | `finance@iclean.local` | `ADMIN_FINANCE` |

Seeded provider businesses: `provider@iclean.local` (Demo Provider), `atlas@iclean.local`
(Atlas Pressing), `ocean@iclean.local` (Ocean Wash), `rabat@iclean.local` (Rabat Clean),
`marrakech@iclean.local` (Marrakech Fresh).

## Known gaps

- Pickup frontend modals (provider submission and client confirmation/adjustment) are not
  wired into the UI yet; the backend endpoints exist and accept JSON.
- The scheduled 2-hour pickup auto-lock is a placeholder in `PickupService`; the repository
  has an `autoLockTimeout` method, but no timeout scan is scheduled yet.
- Pickup records are not yet tied to the high-level order/inventory flow (the V018
  `order_id` column references `booking_requests`), and `client_user_id` is not derived
  automatically on pickup creation yet.
- `apps/`, `packages/` and `contracts/` remain reserved; the actual web client is in
  `frontend/` and there is no committed OpenAPI file yet.

## Related documentation

- [`backend/README.md`](backend/README.md) — backend API, config, tests
- [`frontend/README.md`](frontend/README.md) — frontend routes, features, build
- [`docs/adr/`](docs/adr/README.md) — architecture decision records
- [`docs/state-catalogue.md`](docs/state-catalogue.md) — states, commands, guards, invariants
- [`docs/data-model.md`](docs/data-model.md) — database schema reference
- [`docs/learning/README.md`](docs/learning/README.md) — learning guide index and roadmap
- [`infra/README.md`](infra/README.md) — local containers configuration

## Contributing

New work follows the established patterns:

1. **Small steps** — each change builds, tests and runs before the next begins.
2. **Quality gates** remain green (Spotless, Error Prone, Enforcer).
3. **Tests** use JUnit 5 and jqwik property-based tests where appropriate.
4. **Documentation** is updated for each change (READMEs, data model, ADR if a decision changes).
5. **Commits** are atomic and describe the change.

---

*Project: Laundry Platform — trust-first laundry marketplace*
*Architecture Plan: Dec 2026*
*Build Status: 118 tests, 0 failures, Spotless/Error Prone green, frontend static export builds*

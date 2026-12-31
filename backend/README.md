# Laundry Platform Backend

Spring Boot 4.2 REST API for the Laundry Platform — a trust-first laundry marketplace.
Built with Java 25 language level, Spring Modulith, Spring JDBC (`JdbcClient`), Flyway and
PostgreSQL 18 + PostGIS. Built with Maven via the Maven Wrapper.

## Quick start

Prerequisites: JDK 25+, Docker (for local PostgreSQL via `infra/compose.yaml`).

```powershell
# From repository root: start PostgreSQL, SeaweedFS, Mailpit
docker compose -f infra/compose.yaml up -d

# From backend/
.\mvnw.cmd -B clean verify      # compile, run 118 tests, package jar
.\mvnw.cmd spring-boot:run      # http://localhost:8080
```

The application applies all 17 Flyway migrations at startup and seeds demo accounts and
demo posts (unless `DEMO_SEED_ACCOUNTS=false`). Health check:

```powershell
curl.exe http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

## Configuration

Key settings in `src/main/resources/application.yml`:

| Variable | Default | Purpose |
|---|---|---|
| `DB_HOST` | `localhost` | PostgreSQL host |
| `POSTGRES_PORT` | `5433` | PostgreSQL port (5433 in local Compose) |
| `POSTGRES_DB` | `laundry` | Database name |
| `POSTGRES_USER` | `laundry` | Database user |
| `POSTGRES_PASSWORD` | `change-me-local` | Database password |
| `SERVER_PORT` | `8080` | HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://127.0.0.1:3000` | Browser origins allowed to call the API |
| `DEMO_SEED_ACCOUNTS` | `true` | Seed demo accounts/posts on startup |

Multipart limits: each photo up to 3 MB, request up to 20 MB. Uploads accept JPEG, PNG
and WebP (`provider_post_images` check constraint).

## Module layout

Ten Spring Modulith modules under `com.laundry`; each owns its `internal` packages and
the `ModularityTest` enforces boundaries:

| Module | Responsibility |
|---|---|
| `shared` | policies, outbox, idempotency keys, security/web configuration, error handling |
| `identity` | users, roles, sessions, addresses, password auth (`AuthController`) |
| `provider` | provider profiles/offerings, posts/feed, comments/stars, client requests/quotes, pickup API |
| `booking` | requests, quotations, transport legs, quotation-to-order bridge |
| `fulfilment` | orders, processing steps, transport incidents |
| `custody` | records, revisions, items, confirmations, evidence, return inspections |
| `money` | commission policies, snapshots, payments, refunds, ledger |
| `resolution` | disputes, compensations, reviews |
| `notification` | message/chat tables (schema) |
| `audit` | append-only audit events |

## Database migrations

17 Flyway migrations in `src/main/resources/db/migration/` (V001–V018, no V012),
creating 57 tables:

| Migration | Contents |
|---|---|
| `V001` | extensions, shared policy/flag/outbox/idempotency tables |
| `V002` | identity users, roles, addresses, OTP challenges, sessions |
| `V003` | provider categories, service types, profiles, verifications, offerings, pricing rules, working hours, responsibility clauses |
| `V004` | booking requests, items, photos, quotations, quotation items |
| `V005` | fulfilment orders, transport legs, processing steps, incidents |
| `V006` | custody records, revisions, items, confirmations, evidence, return inspections |
| `V007` | money commission policies/snapshots, payments, refunds, ledger accounts/entries, earnings |
| `V008` | resolution disputes, dispute events, compensations, reviews |
| `V009` | notification messages, chat threads/messages, audit events |
| `V010` | money integrity guards (append-only snapshot trigger, deferred ledger balance trigger, index) |
| `V011` | `event_publication` registry + actor-scoped idempotency key changes |
| `V013` | email/password support (`identity_users.password_hash`) |
| `V014` | Bearer session token hash (`identity_users.token_hash`) |
| `V015` | provider posts, services, images, comments, stars |
| `V016` | `provider_posts.pickup` boolean |
| `V017` | `client_requests`, `client_request_quotes`, provider delivery pricing columns |
| `V018` | `order_pickups` with photo evidence, confirmation state and damage liability |

See [`../docs/data-model.md`](../docs/data-model.md) for columns, constraints and
triggers, and [`../docs/state-catalogue.md`](../docs/state-catalogue.md) for state
vocabularies.

## API overview

All errors return `{ "error": "message" }` with appropriate HTTP status (`400`, `401`,
`403`, `404`, `409`). Protected endpoints require `Authorization: Bearer <sessionToken>`
from login/register.

### Authentication (`/api/auth`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register a `CUSTOMER` or `PROVIDER` account (with address, optional business name/coordinates) |
| `POST` | `/api/auth/login` | Public | Email/password login; returns user + `sessionToken` |
| `GET` | `/api/auth/me` | Bearer | Current user from session token |
| `POST` | `/api/auth/logout` | Bearer | Revoke current session token |

### Providers (public)

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/providers` | Search providers: optional `city`, `lat`, `lng`, `radiusKm` |
| `GET` | `/api/providers/cities` | List cities that have providers |
| `GET` | `/api/providers/{providerId}` | Public provider profile with post count and stars |
| `GET` | `/api/providers/{providerId}/posts` | Provider's posts |

### Feed and posts (public read, authenticated write for comments/stars)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/feed?limit=&offset=` | Public | Paginated feed of provider posts |
| `GET` | `/api/posts/images/{imageId}` | Public | Serve an image stored in PostgreSQL |
| `GET` | `/api/posts/{postId}/comments` | Public | List comments |
| `POST` | `/api/posts/{postId}/comments` | Bearer | Add comment (`{ "body": "..." }`) |
| `DELETE` | `/api/posts/{postId}/comments/{commentId}` | Bearer | Delete own comment (or admin) |
| `PUT` / `DELETE` | `/api/posts/{postId}/star` | Bearer | Star / unstar a post ("Clean") |

### Provider dashboard (`/api/provider`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/provider/profile` | Provider | Own provider profile |
| `GET` | `/api/provider/posts` | Provider | Own posts |
| `POST` | `/api/provider/posts` | Provider | Create post: `multipart/form-data` with JSON `post` part and repeatable `photos` files |
| `PUT` | `/api/provider/posts/{postId}` | Provider | Update own post (`multipart/form-data`) |
| `DELETE` | `/api/provider/posts/{postId}` | Provider | Delete own post |

Post JSON payload (`PostWriteRequest`): `title`, `bio`, `locationLabel`, `pickup`
(boolean), `services` (list of `{ serviceCode, label, price, currency, unit }`),
`keepImageIds` (optional list of existing image ids to retain on update).

### Client requests (`/api/requests`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/requests` | Customer | Create request: `serviceCode`, `itemCount`, `unit` (`PIECE`/`KG`), `budgetPrice`, `budgetCurrency`, `pickupLocation`, `pickupLatitude`, `pickupLongitude`, `readyBy` |
| `GET` | `/api/requests` | Customer | List own requests with quotes |
| `GET` | `/api/requests/{requestId}` | Owner or provider | Request detail with quotes |
| `POST` | `/api/requests/{requestId}/quotes/{quoteId}/accept` | Customer | Accept quote; withdraws other pending quotes, sets request `ACCEPTED` |
| `POST` | `/api/requests/{requestId}/quotes/{quoteId}/decline` | Customer | Decline quote; request returns to `OPEN` if no pending quotes remain |

### Provider requests and quotes (`/api/provider/requests`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/provider/requests?lat=&lng=&limit=&offset=` | Provider | List open requests (nearest first when coordinates are supplied), excluding requests already quoted by this provider |
| `POST` | `/api/provider/requests/{requestId}/quote` | Provider | Submit quote: `{ quotedPrice, quotedCurrency, note }`; one quote per provider/request; delivery price is copied from the provider profile (0 when delivery is included or no price is set) |

### Pickup evidence (`/api/pickups`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/pickups/{orderId}` | Provider | Submit pickup: `actualCount`, `unit`, `photos` (non-empty list of photo objects), `providerNotes`, `damageReported`, optional `damagePhotos`, `damageNotes`. Returns `201`. |
| `POST` | `/api/pickups/{pickupId}/confirm` | Customer | Confirm (`confirm: true`) or request adjustment (`confirm: false` + `clientCount`, optional `clientNotes`) |
| `POST` | `/api/pickups/{pickupId}/adjustment` | Provider | `{ "accept": true|false }` to accept client count (`LOCKED`) or reject (`DISPUTED`) |
| `POST` | `/api/pickups/{pickupId}/dispute/resolve` | `ADMIN_SUPER_ADMIN` | `{ "finalCount": N, "damageLiability": "PROVIDER"|"CLIENT"|"DISPUTED"|"SPLIT" }` |
| `GET` | `/api/pickups` | Provider | List own pickup records |
| `GET` | `/api/pickups/client` | Customer | List pickup records where the caller is the client |
| `GET` | `/api/pickups/{pickupId}` | Provider/owner/Admin | Pickup detail |

Photo object shape (`PickupPhoto`): `{ "url": "...", "itemNumber": 1, "timestamp": "2026-12-30T10:00:00Z", "description": "..." }`
— `timestamp` (ISO-8601 offset datetime) and `description` may be omitted/null.

Pickup statuses: `PROVIDER_SUBMITTED` → `LOCKED` or `ADJUSTMENT_REQUESTED`;
`ADJUSTMENT_REQUESTED` → `LOCKED` or `DISPUTED`; `DISPUTED` → `LOCKED` (admin).
`LOCKED` is terminal. Damage liability values: `PROVIDER`, `CLIENT`, `DISPUTED`, `SPLIT`.

**Known gaps:** pickup frontend UI is not wired yet; the 2-hour auto-lock scheduled job
is a placeholder (`autoLockTimeouts()`); pickup submission does not yet resolve
`client_user_id` from the order by itself, and `order_pickups.order_id` currently
references `booking_requests`. See the root README "Current gaps" section.

## Tests and quality gates

```powershell
.\mvnw.cmd -B spotless:apply
.\mvnw.cmd -B clean verify
.\mvnw.cmd -B test "-Dtest=ModularityTest,ApplicationSmokeTest,SchemaIntegrationTest"
```

- 118 tests across unit, jqwik property, integration (Testcontainers) and smoke suites.
- `spotless:check` enforces Google Java Format; Error Prone runs with `-Werror`;
  Maven Enforcer requires Java 25+ and Maven 3.9.16+.
- `SchemaIntegrationTest` expects 17 migrations and the current table set.

## Demo accounts

Password for all seeded accounts: `Iclean2026!`

`client@iclean.local` (CUSTOMER), `provider@iclean.local` (PROVIDER),
`admin@iclean.local`, `verifier@iclean.local`, `support@iclean.local`,
`finance@iclean.local` (admin subroles), plus seeded provider accounts
`atlas@iclean.local`, `ocean@iclean.local`, `rabat@iclean.local`,
`marrakech@iclean.local`.

## Related documentation

- [`../docs/data-model.md`](../docs/data-model.md) — schema reference
- [`../docs/state-catalogue.md`](../docs/state-catalogue.md) — state catalogue
- [`../docs/adr/019-provider-posts-requests-and-pickup.md`](../docs/adr/019-provider-posts-requests-and-pickup.md) — extension schema rationale
- [`../README.md`](../README.md) — project overview and quick start

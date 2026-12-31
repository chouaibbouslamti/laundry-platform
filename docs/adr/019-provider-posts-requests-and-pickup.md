# ADR 019 — Provider posts, client requests/quotes and pickup evidence live in the provider module

- **Status:** Accepted
- **Date:** 30 December 2026
- **Context:** The marketplace grew beyond the original provider catalog and quotation
  flow to include provider announcements with photos, client wash requests with provider
  quotes, and photo-evidenced pickup confirmation records.

## Decision

1. **Provider posts (`V015`, `V016`)** are owned by the `provider` module with tables
   `provider_posts`, `provider_post_services`, `provider_post_images`,
   `provider_post_comments` and `provider_post_stars`. Any provider profile (including
   `DRAFT`/unverified) can publish; the API derives the verified badge from
   `provider_profiles.status = 'VERIFIED'`. A post carries a `pickup` boolean (V016).
   Post photos are stored inline in PostgreSQL (`provider_post_images.image_data` bytea,
   max 3 MB, JPEG/PNG/WebP) rather than in SeaweedFS so the demo stack has no additional
   runtime dependency. Comments and stars are scoped to a post and user; star toggling
   is a unique `(post_id, user_id)` pair.

2. **Client requests and quotes (`V017`)** are also implemented in the `provider` module
   (package `com.laundry.provider.internal.*`) as a fast vertical slice rather than
   wiring the existing `booking` state machines. Table `client_requests` stores the
   client's service code, item count and unit (`PIECE`/`KG`), budget, pickup location and
   coordinates, ready-by time and status (`OPEN`, `QUOTED`, `ACCEPTED`, `EXPIRED`,
   `CANCELLED`). Table `client_request_quotes` stores one quote per provider per request
   (`UNIQUE (request_id, provider_user_id)`) with quoted price, delivery price/currency,
   note and status (`PENDING`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`). `provider_profiles`
   gains `delivery_included`, `delivery_price` and `delivery_currency`; when a provider
   quotes, the quote snapshots either zero delivery (included/unset) or the profile's
   delivery price. Accepting one quote marks it `ACCEPTED`, withdraws the other pending
   quotes and moves the request to `ACCEPTED`; declining a quote leaves the request
   `OPEN` when no pending quotes remain.

3. **Pickup evidence (`V018`)** is stored in `order_pickups`. A provider submits actual
   count, unit and a JSONB array of photo objects (`url`, `itemNumber`, `timestamp`,
   `description`) plus optional damage evidence (`damage_reported`, `damage_photos`,
   `damage_notes`). The client confirms (record becomes `LOCKED` with `final_count` and
   `locked_at`) or requests an adjustment (`ADJUSTMENT_REQUESTED` with `client_count` and
   `client_notes`). The provider then accepts the client count (`LOCKED`) or rejects it
   (`DISPUTED`); a platform `ADMIN_SUPER_ADMIN` resolves a dispute with a final count and
   `damage_liability` (`PROVIDER`, `CLIENT`, `DISPUTED`, `SPLIT`). Locked records reject
   further state changes in the service.

## Consequences

- The feature slice is self-contained in the provider module and preserves the
  module-boundary rules (`ModularityTest`); it does not read booking/custody tables
  directly.
- The request/quote statuses are application-level values, not the pure `booking`
  state machines from Step 3. Aligning them with `RequestStateMachine` /
  `QuotationStateMachine` (and creating fulfilment orders/custody revisions on quote
  acceptance) remains future work.
- Post images are kept in Postgres to keep local setup simple; moving them to SeaweedFS
  later would require a migration of `provider_post_images`.
- Pickup `order_id` references `booking_requests` in V018. The pickup frontend modals
  and the scheduled 2-hour auto-lock are not completed yet; they can be added without
  changing the table shape, and the auto-lock should reuse the existing
  `OrderPickupRepository.autoLockTimeout` update.

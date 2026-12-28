# Step 7: Provider registration, catalog and quotation-to-order bridge

**Plan phase:** Phase 2 – First slice

## What you learn

- How provider profiles are defined and managed (DRAFT → PENDING_VERIFIED → LISTABLE state machine)
- How service offerings with pricing are modeled and exposed via a repository
- How the quotation‑to‑order bridge works: when a customer accepts a quotation, an order is created, transport legs are generated, and the request is moved to CONVERTED
- The pure state machines that drive the booking and custody lifecycles, free of Spring dependencies
- How the `BookingService` mediates transactions with `SELECT … FOR UPDATE` row locking
- How the custody dual‑confirmation flow integrates with order completion

## Provider registration

A provider goes through a three‑state lifecycle:

1. **DRAFT** – the profile is being filled in and not yet visible to customers
2. **PENDING_VERIFIED** – the provider has submitted required information; an administrator must verify
3. **LISTABLE** – the provider is visible in the catalog and can submit quotations

The pure state machine (`ProviderStateMachine`) governs allowed transitions; the `ProviderService` application service adds the business logic (e.g. `requireVerification()`, `setListable()`). Persistence is handled by `ProviderProfileRecord` and `ProviderRepository`, which store the profile data including user association, city, and listable flag.

## Service offerings

Each provider can list multiple service offerings, each with a specific price structure. Offerings use the `ProviderOfferingRecord` / `ProviderOfferingRepository` pattern, similar to the provider profile. Service types include:

- `WASH_AND_FOLD` – washed and folded by weight
- `DRY_CLEAN` – dry cleaning service
- `IRONING_ONLY` – pressing/ironing only
- `DELICATE` – special care for fragile items

Each offering has a `unit` (e.g. `KG`, `PER_ITEM`) and a `basePrice` (the price per unit). Offerings are active/inactive managed via the repository’s `findListableProviders()` method, which filters by `listable = true`.

## Quotation submission flow

When a provider accepts a request, they submit one or more quotations with pricing for the available service types. The flow is:

1. Customer submits a `Request` (with optional photos)
2. Provider accepts the request → request moves to **ACCEPTED** state
3. Provider submits a `Quotation` via `BookingService.submitQuotation()`:
   - A new `NewQuotation` record is created, starting in **SENT** state
   - The quotation is tied to the same `requestId` and the provider’s `providerId`
   - The expiry clock starts from the `quotation_validity_hours` policy
   - The database’s partial unique index enforces at most one quotation in SENT state per request
4. Customer reviews the quotation and either accepts or requests changes

The pure `QuotationStateMachine` handles the state transitions: `SENT` → `ACCEPTED` (customer acceptance), `SENT` → `CHANGE_REQUESTED` (customer clarification), `ACCEPTED` → `SUPERSEDED` (new version supersedes old one). The machine stays free of Spring – only the `BookingService` uses it within transactions.

## Quotation acceptance and order creation

When the customer accepts a quotation, `BookingService.acceptQuotationAndCreateOrder()` is called. This is the critical bridge between the quotation phase and the order/fulfilment phase. In one transaction it:

1. Moves the quotation to **ACCEPTED** state via `QuotationCommand.ACCEPT`
2. Creates an `Order` with the quoted amount, copying customer/provider from the original request
3. Creates two `TransportLeg`s (collection and delivery) in **PLANNED** state
4. Moves the request from **ACCEPTED** to **CONVERTED** via `RequestCommand.CONVERT`

The method returns the created `OrderRecord`, which becomes the root for the custody and fulfilment lifecycle.

## End‑to‑end flow summary

```
Customer request
↓
Provider accepts request
↓
Provider submits quotation (pricing per service type)
↓
Customer accepts quotation
↓
BookingService.acceptQuotationAndCreateOrder()
   ↳ Quotation → ACCEPTED
   ↳ Order created with quoted amount
   ↳ Transport legs (collection + delivery, PLANNED)
   ↳ Request → CONVERTED
↓
Collection begins
   ↳ Call BookingService.startCustody(orderId, bagSeal, declaredPieces)
   ↳ Opens custody record with bag seal and piece count
   ↳ Custody record state: OPEN
↓
Inventory revision submitted
   ↳ Call BookingService.submitRevision(custodyRecordId, submittedBy, priceDiffersFromQuote, totalAmount, currency, items)
   ↳ Creates revision in OPEN state with item lines (garment ref, category, service type, quantity, unit price)
   ↳ Revision State Machine: OPEN
↓
First party confirms
   ↳ Call BookingService.confirmCustomerRevision(revisionId, actorId) or
      BookingService.confirmProviderRevision(revisionId, actorId)
   ↳ Revision moves to CONFIRMED_BY_CUSTOMER or CONFIRMED_BY_PROVIDER
   ↳ Only the other party can now confirm
↓
Second distinct party confirms → LOCKED
   ↳ The distinct party's confirmation moves the revision to LOCKED
   ↳ LOCKED is terminal: no further confirmation or supersede possible
   ✅ Price gate now unlocked – order can proceed to completion
↓
Price gate → Order completion
   ↳ Order state advances through processing steps
   ↳ Fulfilment transport legs executed (collection → delivery)
   ↳ Items returned with return inspection
↓
Price gate → Order completion
```

## Key pure state machines

- **`ProviderStateMachine`** – DRAFT → PENDING_VERIFIED → LISTABLE, with transition validation
- **`QuotationStateMachine`** – SENT ↔ ACCEPTED ↔ REJECTED ↔ SUPERSEDED, no Spring dependencies
- **`RequestStateMachine`** – SUBMITTED → ACCEPTED → CONVERTED (after quotation acceptance), with CANCEL_REQUEST and EXPIRE_REQUEST
- **`RevisionStateMachine`** – OPEN → CONFIRMED_BY_CUSTOMER/CONFIRMED_BY_PROVIDER → LOCKED (dual confirmation)

## Evidence upload (Item 5)

The `custody_evidence` table stores immutable evidence metadata per custody record (and optionally per revision). Evidence is append-only – `UPDATE` and `DELETE` are rejected by the `shared_reject_append_only_mutation()` trigger.

- **`EvidenceRecord`** – `id`, `custody_record_id`, `revision_id` (nullable), `kind` (`INTAKE_PHOTO`, `RETURN_PHOTO`, `DISCREPANCY_PHOTO`, `DOCUMENT`, `OTHER`), `storage_key` (object‑store path), `content_type`, `byte_size`, `sha_256`, `capture_time`
- **Upload flow**: call `BookingService.uploadEvidence(custodyRecordId, kind, storageKey, contentType, byteSize, sha256, revisionId, captureTime)` → inserts into `custody_evidence` with append‑only guard
- **Discrepancy handling**: `DISCREPANCY_PHOTO` kind flags items that don’t match the inventory; recorded in the revision state machine for later resolution
- **Linkage**: evidence may be attached to a custody record (global) or to a specific revision (per‑revision findings)

## Item 6: Dual‑confirmation lock completion

The `RevisionStateMachine` enforces the dual‑confirmation protocol that locks an inventory revision:

- **OPEN** → first party confirms → **CONFIRMED_BY_CUSTOMER** or **CONFIRMED_BY_PROVIDER**
  - Only the *other* party may now confirm
- **CONFIRMED_BY_CUSTOMER** → provider confirms → **LOCKED**
- **CONFIRMED_BY_PROVIDER** → customer confirms → **LOCKED**
- **LOCKED** is terminal: no further confirmation or `SUPERSEDE` can change a locked revision
  - Children (`custody_revision_items`, `custody_confirmations`) become immutable too
- **SUPERSEDE** replaces an open or half‑confirmed revision with a new one (revision number increments), restarting the confirmation flow
  - A locked revision cannot be superseded

**Transaction pattern** (in `BookingService`):

1. `confirmCustomerRevision(revisionId, actorId)` → records `CUSTOMER` confirmation, moves state via `RevisionStateMachine`
2. `confirmProviderRevision(revisionId, actorId)` → records `PROVIDER` confirmation, moves state via `RevisionStateMachine` to **LOCKED**
3. After both confirmations, the revision is locked and the order proceeds to the **price gate**

**Discrepancy handling** (before lock):

- If `priceDiffersFromQuote` is `true`, the revision notes this flag
- The provider may submit a correction via `submitCorrection()` which creates a new `OPEN` revision
- Until both parties confirm, either can `SUPERSEDE` to replace the current revision

**Price gate unlock**:

- ✅ Once the revision is **LOCKED**, the price gate is open
- The order can advance through processing steps
- Fulfilment transport legs execute (collection → delivery)
- Items are returned with return inspection
- Order completion is recorded
```
```

## Relevant files

- `ProviderProfileRecord` / `ProviderRepository` – provider profile persistence
- `ProviderService` – `createProfile()`, `requireVerification()`, `setListable()`
- `ProviderOfferingRecord` / `ProviderOfferingRepository` – service offering persistence
- `QuotationStateMachine` – pure state machine for quotation versions
- `BookingService.acceptQuotationAndCreateOrder()` – the quotation→order bridge
- `BookingService.submitQuotation()` – submit a new quotation version
- `BookingService.uploadEvidence()` – upload evidence metadata (Item 5)
- `BookingService.startCustody()` – open custody record at collection (Item 4)
- `BookingService.submitRevision()` – submit inventory revision (Item 4)
- `BookingService.confirmCustomerRevision()` / `confirmProviderRevision()` – dual confirmation (Items 4, 6)
- `BookingService.confirmCustomerRevision()` / `confirmProviderRevision()` – dual confirmation lock completion (Item 6)
- `RequestStateMachine` – request state transitions including CONVERT
- `RevisionStateMachine` – dual confirmation for inventory revisions and lock completion
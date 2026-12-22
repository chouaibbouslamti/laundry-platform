# contracts/

Machine-readable contracts that both the backend and the web clients depend on.
**Empty on purpose for now** — the first endpoint is the Actuator health probe, which is
owned by Spring Boot, not by our API.

Planned contents:

- `openapi.yaml` — every REST endpoint under `/api/v1`, written before the controller that
  implements it (Phase 2). Breaking changes fail CI through the contract diff gate.
- `events/` — JSON schemas for domain events that cross module boundaries, each carrying a
  version number.

API rules from the plan:

- Every state change is a command: `POST /api/v1/orders/{id}/commands/start-processing`.
- Commands carry an `Idempotency-Key`; the same key with a different body returns `422`.
- Mutating requests carry `If-Match` with the resource version; stale writes return `412`.
- Errors use RFC problem details with a stable error code.

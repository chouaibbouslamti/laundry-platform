# contracts/

Machine-readable contracts that both the backend and the web clients depend on.

## Current status

No `openapi.yaml` or event schemas are committed yet. The implemented REST endpoints are
defined by the Spring controllers under `backend/src/main/java/com/laundry/*/internal/web/`
and are documented for developers in [`../backend/README.md`](../backend/README.md) and
[`../frontend/README.md`](../frontend/README.md).

API conventions in use:

- Errors return a small JSON shape: `{ "error": "message" }`.
- Protected endpoints use `Authorization: Bearer <sessionToken>` obtained from
  `/api/auth/login` or `/api/auth/register`.
- Photo uploads use `multipart/form-data` (post JSON in a `post` part, files in repeated
  `photos` parts).
- `Idempotency-Key` support is persisted in `shared_idempotency_keys` (actor-scoped as of
  V011) and is used by the application filter for mutating requests.

## Planned contents

- `openapi.yaml` — every REST endpoint under `/api/v1`, written before the controller that
  implements it (Phase 2). Breaking changes would fail CI through a contract diff gate.
- `events/` — JSON schemas for domain events that cross module boundaries, each carrying a
  version number.

Longer-term API rules from the plan:

- Every state change is a command: `POST /api/v1/orders/{id}/commands/start-processing`.
- Commands carry an `Idempotency-Key`; the same key with a different body returns `422`.
- Mutating requests carry `If-Match` with the resource version; stale writes return
  `412`.
- Errors use RFC problem details with a stable error code.

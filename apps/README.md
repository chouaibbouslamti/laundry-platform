# apps/

Web clients live here. **Empty on purpose for now.**

| App | Who uses it | Stack | Arrives |
|---|---|---|---|
| `apps/web/` | Customers and laundry providers (one installable web app) | Next.js 16, TypeScript | Phase 2 — first vertical slice |
| `apps/admin/` | Administrators (verifier, support, finance, super admin) | Next.js 16, TypeScript | Phase 2 |

Why not yet? The trust model is proven on the backend first (Phase 1), then by a first
vertical slice with real screens (Phase 2). Starting the front ends before the API contract
exists would mean building against a moving target.

Rules for when they arrive:

- `apps/*` may import `packages/*`; `packages/*` never imports `apps/*`.
- `apps/web` and `apps/admin` never import each other.
- The API client is generated from `contracts/openapi.yaml`, not written by hand.

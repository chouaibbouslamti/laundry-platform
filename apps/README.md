# apps/

Reserved directory for the planned multi-app layout. **Currently empty** — the working
web client lives in [`../frontend/`](../frontend/).

The Next.js 14 PWA in `frontend/` serves every role in one installable app:

- `/providers/`, `/feed/`, `/providers/view/` — public discovery, feed and provider profiles
- `/request/`, `/quotations/`, `/order/`, `/custody/` — customer flows
- `/provider/` — provider workspace
- `/admin/` — admin console (role-gated)

| Planned app | Who uses it | Stack | Status |
|---|---|---|---|
| `apps/web/` | Customers, laundry providers and admins (one installable PWA) | Next.js 14, TypeScript | Implemented under `frontend/` |
| `apps/admin/` | Administrators (verifier, support, finance, super admin) | Next.js 14, TypeScript | Admin routes live under `frontend/app/admin/` |

Rules if the apps are split later:

- `apps/*` may import `packages/*`; `packages/*` never imports `apps/*`.
- `apps/web` and `apps/admin` never import each other.
- The API client is generated from `contracts/openapi.yaml`, not written by hand.

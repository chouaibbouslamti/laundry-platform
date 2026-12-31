# packages/

Shared TypeScript code used by the web apps. **Currently empty** — the working Next.js
PWA lives in [`../frontend/`](../frontend/) and keeps its API client and helpers in
`frontend/lib/`.

Planned extraction:

- `api-client/` — typed client derived from `contracts/openapi.yaml`; not edited by hand.
- `ui/` — shared accessible components, right-to-left ready.
- `i18n/` — French and Arabic translations when localization is added (the current UI is
  English).

Nothing in `packages/` may import from `apps/`.

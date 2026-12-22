# packages/

Shared TypeScript code used by the web apps. **Empty on purpose for now.**

Planned packages (Phase 2):

- `api-client/` — generated from `contracts/openapi.yaml`; never edited by hand.
- `ui/` — shared accessible components, right-to-left ready.
- `i18n/` — French and Arabic translations (the interface is French and Arabic RTL).

Nothing in `packages/` may import from `apps/`.

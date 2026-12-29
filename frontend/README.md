# Laundry Platform Frontend

Next.js 14 PWA (static export) for the Laundry Platform.

## Scripts

- `npm run dev` — start dev server at `http://localhost:3000`
- `npm run build` — static export to `out/`
- `npm run preview` — serve `out/` locally for smoke testing

## Jenkins Integration

This frontend is built by the Jenkins pipeline:

1. `Frontend build` stage: `npm ci && npm run build` → emits `frontend/out/`
2. `Archive artifact` stage: archives `frontend/out/**`
3. `Container image` stage: builds `laundry-frontend:${FRONTEND_IMAGE_TAG}` using `frontend/Dockerfile`
4. `Image smoke test` stage: verifies all expected routes + PWA assets exist in `frontend/out/`

## Routes (validated by Jenkins smoke test)

- `/` — Homepage
- `/admin/` — Admin console
- `/providers/` — Provider discovery
- `/providers/[id]/` — Provider details (static params 1, 2, 3)
- `/request/` — Request creation
- `/quotations/` — Quotation comparison
- `/order/` — Order tracking
- `/custody/` — Custody review
- `/provider/` — Provider dashboard

## PWA Assets (validated by Jenkins smoke test)

- `manifest.webmanifest`
- `sw.js` (service worker)
- `icon-192.png`
- `icon-512.png`
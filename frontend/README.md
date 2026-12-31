# Laundry Platform Frontend

Next.js 14 PWA (static export) for the Laundry Platform — a trust-first laundry
marketplace for Morocco.

## Technology stack

- **Framework**: Next.js 14 (App Router, `output: 'export'`, `trailingSlash: true`)
- **React**: 18.3
- **TypeScript**: 5.4
- **Styling**: Tailwind CSS 3.4
- **Maps**: Leaflet 1.9.4
- **PWA**: service worker, manifest, static export
- **Node.js**: 26.15.1 recommended (used in Jenkins)

## Features

### Authentication

- Email/password login and registration
- Session storage in `localStorage` under `iclean.auth.v1`
- Session re-validation against `/api/auth/me` on load
- Role-based redirects after login and `RoleGate` route protection
- Demo account quick-fill buttons on the login page

### Provider discovery

- City-based search filtering
- Geolocation + radius search through backend providers API
- Leaflet map view with provider locations
- Responsive provider cards with verified badges and "View profile" link

### Provider dashboard (`/provider/`)

- Profile summary with verification status
- **Announcements tab**: create, edit and delete posts with title, bio, location,
  pickup toggle, services/prices (piece or kg) and photo upload (up to 20 photos,
  JPEG/PNG/WebP, 3 MB each)
- **Requests tab**: nearby open client requests with distance, item/unit/budget
  details, and a quote submission modal (price, currency, note; delivery price is
  resolved from the provider profile)

### Public feed (`/feed/`)

- Provider announcements with photo gallery
- Comment system on posts
- "Clean" star toggle (star/unstar per user)
- Pickup badge on posts that offer pickup
- Link to each provider's profile page

### Provider profile (`/providers/view/`)

- Public profile for any provider id (`/providers/view/?id=<providerId>`)
- Verified / Unverified badge based on provider profile status
- Stats (posts, stars), business description and all active posts

### Client requests (`/request/`)

- Request form with service type, item count, budget per piece/kg, pickup location
  with geocoding, ready-by date
- Item count auto-switches the unit to `KG` above 20 items (back to `PIECE` otherwise)
- My requests list with request status and quote cards
- Quote comparison showing total (quoted price × item count + delivery price)
- Accept or decline quotes; accepting withdraws other pending quotes and marks the
  request `ACCEPTED`
- Pickup confirmation modals are not wired into this view yet (see Limitations)

### Admin console (`/admin/`)

- Role-gated admin routes for verification, disputes, ledger and audit views

### Other client views

- `/quotations/` — quotation comparison view
- `/order/` — order tracking view
- `/custody/` — custody review with evidence, inventory and dual confirmation

### PWA

- Web app manifest (`public/manifest.webmanifest`)
- Service worker (`public/sw.js`, cache name `laundry-platform-v5`) caching the app
  shell routes and icons
- Static export to `out/` via `npm run build`

## Limitations

- Pickup confirmation modals (provider submit evidence + client confirm/adjust) are
  not implemented in the frontend yet. The backend exposes `/api/pickups/**`; see
  [`../backend/README.md`](../backend/README.md).

## Scripts

```bash
# Install dependencies
npm ci

# Start development server (http://localhost:3000)
npm run dev

# Build for production (static export to out/)
npm run build

# Preview production build (http://localhost:3000)
npm run preview

# Lint code
npm run lint
```

## Development setup

### Prerequisites

- Node.js 26.15.1 or newer
- Backend API running on `http://localhost:8080`

### Environment variables

Create `.env.local` (optional):

```bash
NEXT_PUBLIC_API_URL=http://localhost:8080
```

Default is `http://localhost:8080` when not specified.

### Running the frontend

```bash
npm ci
npm run dev
```

Open <http://localhost:3000> in a browser. For a production-like check:

```bash
npm run build
npm run preview
```

### Demo accounts

All demo accounts use password: `Iclean2026!`

| Account type | Email | Role | Landing page |
|---|---|---|---|
| Client | `client@iclean.local` | `CUSTOMER` | `/request/` |
| Provider | `provider@iclean.local` | `PROVIDER` | `/provider/` |
| Super admin | `admin@iclean.local` | `ADMIN_SUPER_ADMIN` | `/admin/` |
| Verifier | `verifier@iclean.local` | `ADMIN_VERIFIER` | `/admin/` |
| Support | `support@iclean.local` | `ADMIN_SUPPORT` | `/admin/` |
| Finance | `finance@iclean.local` | `ADMIN_FINANCE` | `/admin/` |

Additional seeded providers: `atlas@iclean.local`, `ocean@iclean.local`,
`rabat@iclean.local`, `marrakech@iclean.local`.

## API integration

The frontend uses a typed API client in `lib/api.ts`:

```typescript
export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080'
).replace(/\/+$/, '');
```

### Authentication

Session tokens are stored in `localStorage` under `iclean.auth.v1` with the shape
`{ token, user }`. The API client injects `Authorization: Bearer <token>` on protected
requests. `lib/auth.tsx` restores the stored session and verifies it with `/api/auth/me`.

### API endpoints used by the frontend

| Endpoint | Method | Description |
|---|---|---|
| `/api/auth/login` | POST | Login with email/password |
| `/api/auth/register` | POST | Register a client or provider account |
| `/api/auth/me` | GET | Validate session and get current user |
| `/api/auth/logout` | POST | Sign out |
| `/api/providers` | GET | List providers (city, `lat`/`lng`, `radiusKm` filters) |
| `/api/providers/cities` | GET | List available cities |
| `/api/providers/{id}` | GET | Public provider profile |
| `/api/providers/{id}/posts` | GET | Provider's posts |
| `/api/feed` | GET | Public feed (`limit`, `offset`) |
| `/api/posts/images/{imageId}` | GET | Serves a post image stored in PostgreSQL |
| `/api/posts/{postId}/comments` | GET / POST | List / add comments |
| `/api/posts/{postId}/comments/{commentId}` | DELETE | Delete own comment (or admin) |
| `/api/posts/{postId}/star` | PUT / DELETE | Star / unstar a post |
| `/api/provider/profile` | GET | Provider's own profile |
| `/api/provider/posts` | GET / POST | List / create posts (multipart: JSON `post` part + `photos`) |
| `/api/provider/posts/{postId}` | PUT / DELETE | Update (multipart) / delete own post |
| `/api/requests` | GET / POST | Client's requests / create request |
| `/api/requests/{requestId}` | GET | Request detail (owner or provider) |
| `/api/requests/{requestId}/quotes/{quoteId}/accept` | POST | Accept a quote |
| `/api/requests/{requestId}/quotes/{quoteId}/decline` | POST | Decline a quote |
| `/api/provider/requests` | GET | Nearby open requests for a provider (`lat`, `lng`, `limit`, `offset`) |
| `/api/provider/requests/{requestId}/quote` | POST | Submit a quote for a request |
| `/api/pickups/{orderId}` | POST | Provider submits pickup count + photos (backend only, not wired in UI) |
| `/api/pickups/{pickupId}/confirm` | POST | Client confirms or requests adjustment |
| `/api/pickups/{pickupId}/adjustment` | POST | Provider accepts/rejects adjustment |
| `/api/pickups/{pickupId}/dispute/resolve` | POST | Admin resolves dispute |
| `/api/pickups` | GET | Current provider's pickups |
| `/api/pickups/client` | GET | Current client's pickups |
| `/api/pickups/{pickupId}` | GET | Pickup detail (provider, client or admin) |

## Routes

| Route | Description | Access |
|---|---|---|
| `/` | Homepage | Public |
| `/feed/` | Public provider feed | Public |
| `/providers/` | Provider discovery | Public |
| `/providers/[id]/` | Static provider pages (ids 1–3) | Public |
| `/providers/view/` | Provider profile by `?id=` query parameter | Public |
| `/request/` | Client request form + my requests + quotes | `CUSTOMER` |
| `/quotations/` | Quotation comparison | `CUSTOMER` |
| `/order/` | Order tracking | `CUSTOMER` |
| `/custody/` | Custody review | `CUSTOMER` |
| `/provider/` | Provider dashboard (announcements + requests) | `PROVIDER` |
| `/admin/` | Admin console | Admin roles |
| `/login/` | Login page | Public |
| `/register/` | Registration | Public |

## Role-based access control

`RoleGate` protects routes client-side; the backend enforces roles and ownership on every
endpoint as well.

```tsx
<RoleGate require="provider" title="the provider workspace">
  <ProviderDashboard />
</RoleGate>
```

Roles: `CUSTOMER`, `PROVIDER`, `ADMIN_SUPER_ADMIN`, `ADMIN_VERIFIER`,
`ADMIN_SUPPORT`, `ADMIN_FINANCE`.

## PWA features

### Static export

```javascript
// next.config.js
module.exports = {
  reactStrictMode: true,
  output: 'export',
  trailingSlash: true,
  images: { unoptimized: true },
};
```

### Service worker

`public/sw.js` caches the app shell (`/`, `/login/`, `/register/`, `/providers/`,
`/providers/view/`, `/feed/`, `/background.jpg`, `/manifest.webmanifest`, icons) and
uses cache-first with network fallback.

### Manifest

`public/manifest.webmanifest` defines app name, start URL, colors and the 192×192 and
512×512 icons.

## Jenkins integration

The pipeline in the repository root builds and checks this frontend:

1. **Frontend build stage**: `npm ci --no-audit --no-fund && npm run build` emits `frontend/out/`
2. **Archive artifact stage**: archives `frontend/out/**`
3. **Container image stage**: builds `laundry-frontend:frontend-${BUILD_NUMBER}` when the export exists
4. **Image smoke test stage**: verifies expected routes and PWA assets exist in `frontend/out/`
5. **Frontend verification stage**: prints build summary

Current smoke-checked files include: `index.html`, `admin/index.html`,
`providers/index.html`, `providers/1/index.html`, `request/index.html`,
`quotations/index.html`, `order/index.html`, `custody/index.html`,
`provider/index.html`, `sw.js`, `manifest.webmanifest`, `icon-192.png`,
`icon-512.png`.

## Docker deployment

```bash
docker build -t laundry-frontend frontend/
docker run -p 3000:80 laundry-frontend
```

The Dockerfile uses a multi-stage build: `npm ci && npm run build` in the build stage,
then nginx serves the static export in the runtime stage.

## Project structure

```
frontend/
├── app/                    Next.js App Router pages
│   ├── admin/              Admin console
│   ├── custody/            Custody review
│   ├── feed/               Public provider feed
│   ├── login/              Login page
│   ├── order/              Order tracking
│   ├── provider/           Provider dashboard
│   ├── providers/          Discovery + [id] + view/
│   ├── quotations/         Quotation comparison
│   ├── register/           Registration
│   └── request/            Client request form + my requests
├── components/
│   ├── auth/               Login/register forms, AuthShell, RoleGate, Field
│   ├── map/                LocationPicker, ProviderMap
│   ├── posts/              FeedView, PostCard, PostComposerModal
│   ├── provider/           ProviderDashboard
│   ├── providers/          ProviderCard, ProviderDiscovery, ProviderProfileView
│   ├── requests/           ClientRequestForm, MyRequestsView, ProviderRequestList
│   ├── HomeActions.tsx
│   └── SiteHeader.tsx
├── lib/
│   ├── api.ts              Typed API client and endpoint wrappers
│   ├── auth.tsx            Auth context, localStorage session, validation
│   ├── posts.ts            Post formatting helpers
│   ├── providers.ts        Provider display helpers
│   └── roles.ts            Role metadata and demo account info
├── public/                 Static assets + PWA files
├── scripts/serve.mjs       Static preview server
├── next.config.js
├── tailwind.config.cjs
├── postcss.config.js
├── tsconfig.json
└── package.json
```

## Troubleshooting

### Port 3000 already in use

```powershell
# Kill Node process on Windows (inspect first if you have other Node apps running)
Get-Process node -ErrorAction SilentlyContinue | Select-Object Id,ProcessName,StartTime
Get-Process node -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.Id -Force }

# Or use another port
$env:PORT=3001; npm run dev
```

### Dev server not responding

1. Start the server in a visible terminal (`npm run dev`) so startup errors are shown.
2. If `.next/` is stale, stop Node, remove `.next` and `out`, then run `npm run build` or
   `npm run dev` again.
3. Check that port 3000 is actually listening: `curl.exe -I http://localhost:3000/`.

### Build fails

```powershell
Remove-Item -Recurse -Force .next, out
npm ci
npm run build
```

### API connection issues

1. Verify the backend is running: <http://localhost:8080/actuator/health>
2. Check `NEXT_PUBLIC_API_URL` in `.env.local`
3. Verify backend CORS allows `http://localhost:3000` (`CORS_ALLOWED_ORIGINS`)

### Authentication not persisting

1. Check `localStorage` for the `iclean.auth.v1` key
2. Verify the token is valid by calling `/api/auth/me`
3. Ensure the backend `/api/auth/me` endpoint is reachable

## License

Part of the Laundry Platform project. See the main repository LICENSE file.

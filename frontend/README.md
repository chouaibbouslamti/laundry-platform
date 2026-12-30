# Laundry Platform Frontend

Next.js 14 PWA (static export) for the Laundry Platform - a trust-first laundry marketplace for Morocco.

## Technology Stack

- **Framework**: Next.js 14.2.35 (App Router)
- **React**: 18.3.1
- **TypeScript**: 5.4
- **Styling**: Tailwind CSS 3.4
- **Maps**: Leaflet 1.9.4
- **PWA**: Static export with service worker and manifest
- **Build**: Static HTML export (`output: 'export'`)

## Features

### Authentication
- Email/password login and registration
- Session token storage in `localStorage` (key: `iclean.auth.v1`)
- Role-based redirects after login
- Demo account buttons for quick testing
- Protected routes with `RoleGate` component

### Provider Discovery
- City-based search filtering
- Geolocation integration
- Leaflet map view with provider locations
- Responsive provider cards with ratings
- Verified provider badges

### Provider Dashboard
- Profile management (edit provider details)
- Post creation with photo upload
- Post editing and deletion
- Service offerings management
- Incoming requests view
- Quotation management

### Public Feed
- Instagram-style feed of provider announcements
- Photo gallery in posts
- Comment system on posts
- Clean star ratings
- Real API integration

### Client Dashboard
- Request creation form
- My requests list
- Quote comparison and acceptance
- Request status tracking

### Admin Console
- Verification queue
- Dispute management
- Ledger view
- Audit log
- Role-gated access (admin roles only)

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

## Development Setup

### Prerequisites
- Node.js 26.15.1 or newer
- npm or yarn
- Backend API running on `http://localhost:8080`

### Environment Variables

Create a `.env.local` file (optional):

```bash
NEXT_PUBLIC_API_URL=http://localhost:8080
```

Default is `http://localhost:8080` if not specified.

### Running the Frontend

```bash
# Install dependencies
npm ci

# Start development server
npm run dev
```

Open http://localhost:3000 in your browser.

### Demo Accounts

All demo accounts use password: `Iclean2026!`

| Account Type | Email | Role | Landing Page |
|--------------|-------|------|-------------|
| Client | `client@iclean.local` | CUSTOMER | `/request/` |
| Provider | `provider@iclean.local` | PROVIDER | `/provider/` |
| Super Admin | `admin@iclean.local` | ADMIN_SUPER_ADMIN | `/admin/` |
| Verifier | `verifier@iclean.local` | ADMIN_VERIFIER | `/admin/` |
| Support | `support@iclean.local` | ADMIN_SUPPORT | `/admin/` |
| Finance | `finance@iclean.local` | ADMIN_FINANCE | `/admin/` |

## API Integration

### Base Configuration

The frontend uses a custom API client in `lib/api.ts`:

```typescript
export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080'
).replace(/\/+$/, '');
```

### Authentication

Authentication tokens are stored in `localStorage`:

```typescript
// Session storage key
const SESSION_KEY = 'iclean.auth.v1';

// Session structure
interface AuthSession {
  token: string;
  user: User;
}
```

The API client automatically includes the Bearer token in request headers.

### Key API Endpoints

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/auth/login` | POST | Login with email/password |
| `/api/auth/register` | POST | Register new user |
| `/api/auth/me` | GET | Get current user |
| `/api/auth/logout` | POST | Logout |
| `/api/providers` | GET | List providers (with city filter) |
| `/api/providers/cities` | GET | List available cities |
| `/api/providers/{id}` | GET | Get provider details |
| `/api/providers/{id}/posts` | GET | Get provider posts |
| `/api/feed` | GET | Get public feed |
| `/api/posts/{id}/comments` | GET/POST | Comments on posts |
| `/api/posts/{id}/star` | POST | Star/unstar post |
| `/api/provider/profile` | GET/PUT | Provider profile |
| `/api/provider/posts` | GET/POST/PUT/DELETE | Provider posts |
| `/api/requests` | GET/POST | Client requests |
| `/api/provider/requests` | GET | Provider incoming requests |
| `/api/quotations` | GET/POST | Quotations |
| `/api/pickups` | POST | Pickup scheduling |

## Routes

| Route | Description | Access |
|-------|-------------|--------|
| `/` | Homepage | Public |
| `/feed/` | Public feed | Public |
| `/providers/` | Provider discovery | Public |
| `/providers/[id]/` | Provider details | Public |
| `/providers/view/` | Provider view | Public |
| `/request/` | Request creation | CUSTOMER |
| `/quotations/` | Quotation comparison | CUSTOMER |
| `/order/` | Order tracking | CUSTOMER |
| `/custody/` | Custody review | CUSTOMER |
| `/provider/` | Provider dashboard | PROVIDER |
| `/admin/` | Admin console | Admin roles |
| `/login/` | Login page | Public |
| `/register/` | Registration | Public |

## Role-Based Access Control

The frontend uses a `RoleGate` component to protect routes:

```typescript
<RoleGate allowedRoles={['CUSTOMER']}>
  <CustomerDashboard />
</RoleGate>
```

Available roles:
- `CUSTOMER` - Can create requests, view quotes
- `PROVIDER` - Can manage profile, create posts, view requests
- `ADMIN_SUPER_ADMIN` - Full admin access
- `ADMIN_VERIFIER` - Can verify providers
- `ADMIN_SUPPORT` - Can handle disputes
- `ADMIN_FINANCE` - Can view ledger

## PWA Features

### Static Export

The frontend is built as a static export using Next.js `output: 'export'`:

```javascript
// next.config.js
module.exports = {
  output: 'export',
  trailingSlash: true,
  images: { unoptimized: true },
};
```

### Service Worker

The service worker (`public/sw.js`) provides offline caching for the app shell.

### Manifest

The PWA manifest (`public/manifest.webmanifest`) includes:
- App name and description
- Theme colors
- Icon references (192x192, 512x512)
- Start URL

### Icons

Icons are auto-generated during build:
- `icon-192.png` - 192x192 PNG
- `icon-512.png` - 512x512 PNG

## Jenkins Integration

This frontend is built by the Jenkins pipeline:

1. **Frontend build stage**: `npm ci && npm run build` → emits `frontend/out/`
2. **Archive artifact stage**: archives `frontend/out/**`
3. **Container image stage**: builds `laundry-frontend:${FRONTEND_IMAGE_TAG}` using `frontend/Dockerfile`
4. **Image smoke test stage**: verifies all expected routes + PWA assets exist in `frontend/out/`

### Jenkins Smoke Test Validations

The Jenkins smoke test verifies the following routes exist in the static export:
- `index.html`
- `admin/index.html`
- `providers/index.html`
- `providers/1/index.html`
- `providers/2/index.html`
- `providers/3/index.html`
- `request/index.html`
- `quotations/index.html`
- `order/index.html`
- `custody/index.html`
- `provider/index.html`
- `feed/index.html`

And PWA assets:
- `sw.js` (service worker)
- `manifest.webmanifest`
- `icon-192.png`
- `icon-512.png`

## Docker Deployment

### Build Docker Image

```bash
docker build -t laundry-frontend frontend/
```

### Run Container

```bash
docker run -p 3000:80 laundry-frontend
```

The Dockerfile uses a multi-stage build:
1. Build stage: Runs `npm ci && npm run build`
2. Runtime stage: nginx serves the static export

## Project Structure

```
frontend/
├── app/                  Next.js App Router pages
│   ├── admin/           Admin console
│   ├── feed/            Public feed
│   ├── login/           Login page
│   ├── order/           Order tracking
│   ├── providers/       Provider discovery
│   ├── provider/        Provider dashboard
│   ├── request/         Request creation
│   ├── quotations/      Quotation comparison
│   └── custody/         Custody review
├── components/          Reusable React components
│   ├── SiteHeader.tsx   Navigation header
│   ├── RoleGate.tsx     Role-based access control
│   └── ...
├── lib/                 Utility libraries
│   ├── api.ts          API client
│   ├── auth.tsx        Authentication utilities
│   └── roles.ts        Role definitions
├── public/              Static assets
│   ├── sw.js           Service worker
│   ├── manifest.webmanifest
│   └── icons/
├── scripts/             Build scripts
│   └── serve.mjs       Static preview server
├── next.config.js       Next.js configuration
├── tailwind.config.js   Tailwind CSS configuration
├── tsconfig.json        TypeScript configuration
└── package.json         Dependencies and scripts
```

## Troubleshooting

### Port 3000 Already in Use

```bash
# Kill process on port 3000 (Windows)
Get-Process node -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.Id -Force }

# Or use a different port
PORT=3001 npm run dev
```

### Build Fails

```bash
# Clean build artifacts
rm -rf .next out node_modules
npm ci
npm run build
```

### API Connection Issues

1. Verify backend is running on `http://localhost:8080`
2. Check `NEXT_PUBLIC_API_URL` in `.env.local`
3. Verify CORS configuration on backend allows `http://localhost:3000`

### Authentication Not Persisting

1. Check browser localStorage for `iclean.auth.v1` key
2. Verify token is valid (check browser DevTools Network tab)
3. Ensure backend `/api/auth/me` endpoint is working

## License

Part of the Laundry Platform project. See main repository LICENSE file.

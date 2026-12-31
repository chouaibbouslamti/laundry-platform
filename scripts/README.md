# scripts/

Developer and operations scripts.

## `bootstrap.ps1` (Windows) and `bootstrap.sh` (macOS/Linux)

Checks the tools needed for local development, creates `.env` from `.env.example` if it
does not exist, and reports what is missing:

- JDK 25 or newer
- Git
- Docker engine + Docker Compose plugin
- Maven Wrapper (`backend\mvnw.cmd` / `backend/mvnw`, reports Maven 3.9.16)
- Node.js (warning only; the Next.js PWA lives in `frontend/`)

```powershell
.\scripts\bootstrap.ps1                 # check only
.\scripts\bootstrap.ps1 -StartInfra     # also start PostgreSQL, SeaweedFS, Mailpit
```

```sh
./scripts/bootstrap.sh
./scripts/bootstrap.sh --start-infra
```

The scripts do not run the application or apply migrations themselves. The backend
applies the 17 Flyway migrations and seeds demo accounts/demo posts on startup.

The plan calls this `make bootstrap`. `make` is not installed on Windows by default, so
the scripts are direct cross-platform entry points: PowerShell on Windows, POSIX `sh`
elsewhere (including Jenkins agents).

## Still planned

- `seed` — standalone development fixture command (currently demo accounts and demo
  posts are seeded automatically by the backend on startup; disable with
  `DEMO_SEED_ACCOUNTS=false`).
- `backup`, `restore` — backup and restore drills (RPO 15 minutes, RTO 4 hours).
- Migration/seed runner for non-default environments (Flyway runs inside the backend
  today).

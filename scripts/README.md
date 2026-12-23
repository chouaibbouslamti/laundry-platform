# scripts/

Developer and operations scripts.

## `bootstrap.ps1` (Windows) and `bootstrap.sh` (macOS/Linux)

Checks the tools needed for local development, creates `.env` from `.env.example` if it
does not exist, and reports what is missing:

- JDK 25 or newer
- Git
- Docker engine + Docker Compose plugin
- Maven Wrapper (`backend\mvnw.cmd` / `backend/mvnw`, reports Maven 3.9.16)
- Node.js (warning only until the web apps arrive in Phase 2)

```powershell
.\scripts\bootstrap.ps1                 # check only
.\scripts\bootstrap.ps1 -StartInfra     # also start PostgreSQL, SeaweedFS, Mailpit
```

```sh
./scripts/bootstrap.sh
./scripts/bootstrap.sh --start-infra
```

The plan calls this `make bootstrap`. `make` is not installed on Windows by default, so
the scripts are direct cross-platform entry points: PowerShell on Windows, POSIX `sh`
elsewhere (including Jenkins agents).

## Still planned

- `seed` — development fixtures once the domain exists.
- `backup`, `restore` — backup and restore drills (RPO 15 minutes, RTO 4 hours).
- In a later step, bootstrap will also run migrations and seed the local database; the
  database is not wired yet.

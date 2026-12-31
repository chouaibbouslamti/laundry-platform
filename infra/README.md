# infra/

Infrastructure as code and local runtime files.

## Local development dependencies (`compose.yaml`)

Starts three local-only services (ports bound to `127.0.0.1`):

| Service | Image | Host port | Purpose |
|---|---|---|---|
| `postgres` | `postgis/postgis:18-3.7` | `5433` (not 5432) | PostgreSQL 18 + PostGIS; the backend connects here and Flyway applies all migrations (V001–V018) at startup |
| `object-storage` | `chrislusf/seaweedfs:4.59` | `9000` | S3-compatible store reserved for evidence files (ADR 014); current post photos are stored in PostgreSQL |
| `mailpit` | `axllent/mailpit:v1.35.1` | SMTP `1025`, UI `8025` | catches local email |

The backend is wired to PostgreSQL: `application.yml` defaults to
`localhost:5433/laundry` with user `laundry` and the local password from `.env`.
Object-storage uploads and email notifications are not wired into the application yet.
Host ports and credentials come from `.env` (created from `.env.example`, never
committed).

```powershell
docker compose -f infra/compose.yaml up -d
docker compose -f infra/compose.yaml ps
docker compose -f infra/compose.yaml logs -f object-storage
docker compose -f infra/compose.yaml down          # add -v to delete data volumes too
```

`postgres` uses host port **5433** by default because a developer machine may already
have a native PostgreSQL on 5432. On a clean machine that is still a fine local port; the
application reads it from environment variables (`DB_HOST`, `POSTGRES_PORT`,
`POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`). From another container on the same
Docker network the port is `postgres:5432` (used by the Jenkins smoke test). See
[docs/data-model.md](../docs/data-model.md).

MinIO is why the object store is SeaweedFS: MinIO became source-only in October 2025 and
no longer publishes official container images. See
[ADR 014](../docs/adr/014-local-object-storage-seaweedfs.md).

## Local Jenkins controller (`jenkins/`)

- `Dockerfile`: `jenkins/jenkins:lts-jdk25` + Git + Docker CLI + buildx plugin + Node.js
  26.15.1 + pinned plugins.
- `plugins.txt`: plugins installed at image build time.
- `compose.yaml`: starts Jenkins at <http://localhost:8081> with a persistent
  `jenkins-home` volume and the host Docker socket. It also sets
  `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal` and adds
  `host.docker.internal:host-gateway` so Testcontainers started by the build can reach
  the mapped ports of its containers on the Docker host.
- `job.xml`: optional template for creating the Pipeline job through the Jenkins REST
  API; the same values can be entered in the "New Item" form.

The pipeline's smoke stage starts an ephemeral `postgis/postgis:18-3.7` container and
the built backend image on a per-build Docker network, so the packaged application is
tested against a real database (Flyway + datasource included in `/actuator/health`). The
frontend smoke check verifies that the static export contains the expected routes and
PWA assets.

**Local demonstration only** — security is off and the container runs as root to use the
Docker socket. Do not expose it to the network. See
[ADR 013](../docs/adr/013-jenkins-ci-cd.md) and the step guide
[`docs/learning/02-developer-workflow.md`](../docs/learning/02-developer-workflow.md).

```powershell
docker compose -f infra/jenkins/compose.yaml up -d --build
docker compose -f infra/jenkins/compose.yaml logs -f jenkins
```

Local Jenkins credentials: user `admin`, password `LaundryLocal-Admin-2026!` (demo
instance only; rotate before any shared use).

## Still planned

1. `Caddyfile` — reverse proxy and TLS for the single production host.
2. `tofu/` — OpenTofu for network, hosts, buckets and DNS (Phase 0 item 3 / Phase 5).
3. `dashboards/` — Grafana dashboards and alert rules.
4. Production Jenkins host/agent definition and registry credentials (Phase 0 item 3).
5. Wire SeaweedFS object storage for evidence files and Mailpit for email delivery.

Production target from the plan: one host running Caddy, the API and both web apps as
containers, with PostgreSQL managed or on a second private host. One image is promoted
from staging to production. No Kubernetes, no ECS.

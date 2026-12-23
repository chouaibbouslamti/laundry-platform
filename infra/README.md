# infra/

Infrastructure as code and local runtime files.

## What exists after Step 2

### `compose.yaml` — local development dependencies

Starts three local-only services (ports bound to `127.0.0.1`):

| Service | Image | Host port | Purpose |
|---|---|---|---|
| `postgres` | `postgis/postgis:18-3.7` | `5433` (not 5432) | PostgreSQL 18 + PostGIS for Phase 1 |
| `object-storage` | `chrislusf/seaweedfs:4.59` | `9000` | S3-compatible store for evidence files (ADR 014) |
| `mailpit` | `axllent/mailpit:v1.35.1` | SMTP `1025`, UI `8025` | catches local email |

The backend is **not wired to these services yet**. PostgreSQL and Flyway arrive in
Step 4 (Phase 1); uploads and notifications arrive later. Host ports and credentials come
from `.env` (created from `.env.example`, never committed).

```powershell
docker compose -f infra/compose.yaml up -d
docker compose -f infra/compose.yaml ps
docker compose -f infra/compose.yaml logs -f object-storage
docker compose -f infra/compose.yaml down          # add -v to delete data volumes too
```

`postgres` uses host port **5433** by default because a developer machine may already
have a native PostgreSQL on 5432. On a clean machine that is still a fine local port; the
application reads it from environment variables when the database is wired.

MinIO is why the object store is SeaweedFS: MinIO became source-only in October 2025 and
no longer publishes official container images. See
[ADR 014](../docs/adr/014-local-object-storage-seaweedfs.md).

### `jenkins/` — local Jenkins controller for learning

- `Dockerfile`: `jenkins/jenkins:lts-jdk25` + Git + Docker CLI + buildx plugin +
  pinned plugins.
- `plugins.txt`: plugins installed at image build time.
- `compose.yaml`: starts Jenkins at <http://localhost:8081> with a persistent
  `jenkins-home` volume and the host Docker socket.
- `job.xml`: optional template for creating the `laundry-platform` Pipeline job through
  the Jenkins REST API; the same values can be entered in the "New Item" form.

**Local demonstration only** — security is off and the container runs as root to use the
Docker socket. Do not expose it to the network. See
[ADR 013](../docs/adr/013-jenkins-ci-cd.md) and the step guide
[`docs/learning/02-developer-workflow.md`](../docs/learning/02-developer-workflow.md).

```powershell
docker compose -f infra/jenkins/compose.yaml up -d --build
docker compose -f infra/jenkins/compose.yaml logs -f jenkins
```

## Still planned

1. `Caddyfile` — reverse proxy and TLS for the single production host.
2. `tofu/` — OpenTofu for network, hosts, buckets and DNS (Phase 0 item 3 / Phase 5).
3. `dashboards/` — Grafana dashboards and alert rules.
4. Production Jenkins host/agent definition and registry credentials (Phase 0 item 3).

Production target from the plan: one host running Caddy, the API and both web apps as
containers, with PostgreSQL managed or on a second private host. One image is promoted
from staging to production. No Kubernetes, no ECS.

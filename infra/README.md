# infra/

Infrastructure as code and local runtime files. **Empty on purpose for now.**

Planned contents, in the order they arrive:

1. `compose.yml` — local development: PostgreSQL 18 with PostGIS, MinIO (S3-compatible
   object store), a mail catcher. Added in Step 2 when the database is wired (Phase 1) or
   earlier if needed.
2. `Caddyfile` — reverse proxy and TLS for the single production host.
3. `tofu/` — OpenTofu for network, hosts, buckets and DNS (Phase 0 item 3 / Phase 5).
4. `dashboards/` — Grafana dashboards and alert rules.

Production target from the plan: one host running Caddy, the API and both web apps as
containers, with PostgreSQL managed or on a second private host. One image is promoted
from staging to production. No Kubernetes, no ECS.

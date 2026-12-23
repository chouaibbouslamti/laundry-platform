# ADR 014 — SeaweedFS instead of MinIO for local object storage

- **Status:** Accepted
- **Date:** 2026-12-23
- **Plan reference:** Section 5, local experience (MinIO as the local S3-compatible store)

## Context

The plan names MinIO as the local S3-compatible object store for evidence files and says
production uses an S3-compatible service. In October 2025 MinIO moved to a
**source-only distribution** and stopped publishing official container images (Docker Hub
and Quay images are no longer available; see minio/minio issue #21647). New environments
can no longer `docker compose up` an official, patched MinIO image.

Only unofficial repackaged MinIO images remain on Docker Hub. Pulling a repackaged image
for a system that will store strangers' evidence photos is a supply-chain risk we should
not take.

## Decision

- Use **SeaweedFS 4.59** (`chrislusf/seaweedfs:4.59`) with its S3 gateway as the local
  development object store in `infra/compose.yaml`, published only on
  `127.0.0.1:9000`.
- Keep the architecture unchanged: the backend still talks to an S3-compatible endpoint
  through configuration (`S3_ENDPOINT`, `S3_BUCKET`, keys) and, later, a `FileStore` port.
  Production can use any S3-compatible service (managed S3, or another operated store)
  without code changes.
- The local container currently runs without an S3 identity configuration because it is
  bound to localhost and no application code talks to it yet. Authentication/identity
  configuration for SeaweedFS is revisited before upload features are added.

## Consequences

- `docker compose` uses a maintained, publicly published image with a pinned version.
- The local S3 API is reachable with standard S3 clients (`http://localhost:9000`);
  an empty `laundry-evidence` bucket can be created with a normal S3 PUT.
- Switching later to a managed S3 service is a configuration change, not domain logic.
- The local service has no authentication yet; it must stay bound to localhost until an
  identity is configured.

## Rejected options

- **Unofficial MinIO repackages (`alpine/minio`, `elestio/minio`, ...):** trust and patch
  supply-chain risk for a security-sensitive product.
- **Building MinIO from source in our Dockerfile:** adds build maintenance and still
  depends on a project that no longer distributes binaries/images.
- **LocalStack S3:** widely used, but much heavier and its feature set/licensing changes
  over time; we only need a small S3 endpoint locally.
- **Garage:** a valid S3-compatible alternative, but it requires a configuration file and
  a manual cluster-layout assignment before the first bucket; too much ceremony for a
  local dev dependency at this stage.

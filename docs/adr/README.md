# Architecture Decision Records (ADRs)

An ADR is a short, numbered note that records **one significant decision**: the context
that forced it, what we decided, what follows from it, and which options we rejected. We
write them so that six months later nobody has to ask "why is it like this?" — and so a
change to a boundary, dependency or data rule comes with a visible, reviewable note.

Format: `NNNN-short-title.md`. Never rewrite the decision in an old ADR; add a new one
that supersedes or amends it.

## Index

| ADR | Decision | Status |
|---|---|---|
| [001](001-modular-monolith.md) | Modular monolith with Spring Modulith, one deployable | Accepted |
| [002](002-java-25-spring-boot-4.md) | Java 25 LTS and Spring Boot 4.2 | Accepted (build tooling amended by 012) |
| [012](012-maven-build-tool.md) | Maven 3.9.16 as the backend build tool (instead of the plan's Gradle) | Accepted |
| [013](013-jenkins-ci-cd.md) | Jenkins Pipeline (`Jenkinsfile`) as CI/CD, instead of GitHub Actions | Accepted |
| [014](014-local-object-storage-seaweedfs.md) | SeaweedFS as the local S3-compatible store, since official MinIO images are gone | Accepted |
| [015](015-state-catalogue-and-pure-state-machines.md) | Canonical state catalogue, pure Java state machines for request/quotation/order/transport leg/revision, jqwik properties in the build | Accepted |
| [016](016-sql-first-persistence-and-testcontainers.md) | SQL-first persistence with Spring JDBC (`JdbcClient`), HikariCP, Flyway migrations and Testcontainers against real PostgreSQL 18 + PostGIS (no JPA/Hibernate) | Accepted |
| [017](017-module-owned-tables-and-database-invariants.md) | Module-prefixed tables without cross-module foreign keys; `CHECK`s, partial unique indexes, append-only and immutable-custody triggers as second line of defence | Accepted |
| [018](018-exact-money-and-double-entry-ledger.md) | Exact `Money` value object (`BigDecimal`, scale 2, currency-safe), commission snapshotted at order creation via `OrderCreated`, cash-first double-entry ledger with deferred balance trigger and immutable snapshots | Accepted |
| [019](019-provider-posts-requests-and-pickup.md) | Provider posts, client requests/quotes and pickup records live in the provider module; post images in PostgreSQL, pickup evidence as JSONB photo arrays | Accepted |

ADR 003 (Next.js web clients, no Flutter), 004 (server-side session cookie), 005
(PostgreSQL 18 + PostGIS), 006 (Modulith event registry + db-scheduler), 007 (one
instance, no Redis yet), 008 (SSE chat), 009 (cash first behind a PaymentGateway port),
010 (ownership checks in services, no row-level security yet), 011 (Docker Compose on one
host) are recorded when the corresponding step needs them. The implemented web client
uses a Next.js static export with Bearer session tokens in `localStorage` rather than a
server-side session cookie, as noted in the implementation docs.

ADR 012–019 are outside the plan's numbered table: they record decisions made during the
build (tooling changes for 012–014, the state-machine catalogue for 015, the persistence
style and schema-ownership rules for 016–017, the money/ledger rules for 018, and the
provider community/request/pickup feature schema for 019).

# Architecture Decision Records (ADRs)

An ADR is a short, dated note that records **one** significant decision: the situation
that forced it, what we chose, what follows from it, and which alternatives we rejected.
Future you (and new teammates) will ask "why is it like this?" — the ADR answers before
anyone has to guess.

## Rules

- One file per decision: `NNN-kebab-case-title.md`, numbered in order.
- Sections: **Status**, **Context**, **Decision**, **Consequences**, **Rejected options**.
- An accepted ADR is never rewritten. If the decision changes, write a new ADR and mark
  the old one `Superseded by NNN`.
- A pull request that changes a module boundary, a dependency or a data rule includes an
  ADR.
- The numbers mirror the plan's decision table (sections 4 and 12) so code, docs and the
  plan stay easy to cross-reference.

## Index

| ADR | Decision | Status |
|---|---|---|
| [001](001-modular-monolith.md) | Modular monolith with Spring Modulith, one deployable | Accepted |
| [002](002-java-25-spring-boot-4.md) | Java 25 LTS and Spring Boot 4.2 | Accepted (build tooling amended by 012) |
| [012](012-maven-build-tool.md) | Maven 3.9.16 as the backend build tool (instead of the plan's Gradle) | Accepted |

ADR 003 (Next.js web clients, no Flutter), 004 (server-side session cookie), 005
(PostgreSQL 18 + PostGIS), 006 (Modulith event registry + db-scheduler), 007 (one
instance, no Redis yet), 008 (SSE chat), 009 (cash first behind a PaymentGateway port),
010 (ownership checks in services, no row-level security yet), 011 (Docker Compose on one
host) are recorded when the corresponding step needs them. ADR 012 is outside the plan's
table: it records a tooling change made after the plan was written.

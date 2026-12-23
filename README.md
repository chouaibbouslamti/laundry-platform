# Laundry Platform

A trust-first laundry marketplace for Morocco: customers book laundry providers, agree a
price, verify the items together, track processing and confirm the return. The product's
value is **verifiable custody** — who held which items, in what condition, from collection
to return.

This repository is the step-by-step build of the architecture and delivery plan
(*Laundry Marketplace: Architecture and Delivery Plan*, Dec 2026). It is also a learning
project: every step is explained in [`docs/learning/`](docs/learning/README.md).

> The earlier `laundry-marketplace/` scaffold (Maven, Thymeleaf, MongoDB) is a separate,
> unrelated project. This repository is the clean implementation of the audited plan:
> Spring Boot 4.2, Spring Modulith, PostgreSQL 18 + PostGIS, Next.js web clients, with
> the backend built by **Maven** (a deliberate switch from the plan's Gradle tooling
> choice — see [ADR 012](docs/adr/012-maven-build-tool.md)).

---

## Status

| Step | Plan phase | What was built | Learning guide |
|---|---|---|---|
| 1 | Phase 0 — Foundations | Monorepo skeleton, Maven + Spring Boot 4.2 + Spring Modulith backend, 10 module placeholders with enforced boundaries, Actuator health endpoint, first tests | [01-foundations.md](docs/learning/01-foundations.md) |
| 2 | Phase 0 — Foundations | Developer workflow, bootstrap, CI gates, formatting | _next_ |

The roadmap of the whole build lives in [docs/learning/README.md](docs/learning/README.md).

---

## Repository layout

```
laundry-platform/
├── backend/      Spring Boot application, one package per module   (Maven, Java 25)
├── apps/         web/ (customer + provider PWA) and admin/ console  (Next.js, from Phase 2)
├── packages/     generated API client, shared UI, translations      (from Phase 2)
├── contracts/    openapi.yaml and event schemas                     (from Phase 2)
├── infra/        Compose files, OpenTofu, Caddy, dashboards         (from Step 2 / Phase 0)
├── docs/         ADRs, learning guides, diagrams, runbooks
├── scripts/      bootstrap, seed, backup, restore                   (from Step 2)
└── .env.example  names of environment variables, no values
```

---

## Quick start (backend only)

Prerequisites: a JDK 25 or newer (this machine has JDK 27; the build compiles at the
Java 25 language level) and Git. Maven is **not** required on your PATH — the repository
ships the Maven Wrapper (`mvnw.cmd` on Windows, `mvnw` on macOS/Linux), which downloads
and runs Maven 3.9.16 on first use.

```powershell
cd backend
.\mvnw.cmd test              # compiles, runs ModularityTest + ApplicationSmokeTest
.\mvnw.cmd spring-boot:run   # starts the app on http://localhost:8080
```

Then open <http://localhost:8080/actuator/health>. Expected response:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

Stop the app with `Ctrl+C`.

> **On this machine:** the repository sits inside OneDrive, where `mvn clean` hit
> transient Windows file locks. A user-level `~/.m2/settings.xml` profile redirects the
> Maven build output outside OneDrive; nothing machine-specific is committed. A normal
> checkout writes to `backend\target\`. Details in
> [01-foundations.md, section 4.7](docs/learning/01-foundations.md#47-build-output-and-the-onedrive-override).

---

## Documentation map

| Document | What it is for |
|---|---|
| [docs/learning/README.md](docs/learning/README.md) | Index of the step-by-step learning guides, commands cheat sheet, planned steps |
| [docs/learning/01-foundations.md](docs/learning/01-foundations.md) | Step 1 explained: Maven, Spring Boot, Spring Modulith, the module map, tests |
| [docs/adr/README.md](docs/adr/README.md) | What an ADR is, how we write them, index |
| [docs/adr/001-modular-monolith.md](docs/adr/001-modular-monolith.md) | Why one deployable with enforced module boundaries |
| [docs/adr/002-java-25-spring-boot-4.md](docs/adr/002-java-25-spring-boot-4.md) | Why Java 25 LTS and Spring Boot 4.2 (and not 3.5) |
| [docs/adr/012-maven-build-tool.md](docs/adr/012-maven-build-tool.md) | Why the backend uses Maven instead of the plan's Gradle tooling |

---

## The ground rules we build by

1. **Custody first.** Discovery, chat and payment support the custody record; they never
   replace it.
2. **One state catalogue.** State machines are pure, tested code; diagrams are generated
   from them, never hand-drawn twice.
3. **Acyclic modules.** A module talks to another only through its public package root or
   its events — never its `internal` packages or tables. `ModularityTest` enforces this.
4. **Money is exact.** No floating point. Cash first; the provider holds the cash, so the
   ledger books a commission receivable, not earnings.
5. **Never change what someone already agreed to.** Corrections are new revisions; locked
   revisions are immutable.
6. **Small steps.** Every step builds, tests, runs and is explained before the next begins.

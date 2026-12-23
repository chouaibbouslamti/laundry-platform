# Learning guides — building the Laundry Platform step by step

This folder is the learning companion to the code. We build the project in **small steps**
that follow the architecture plan (Phase 0 → Phase 1 → Phase 2 → ...). After each step:

- the code compiles, the tests are green and the app runs;
- one guide in this folder explains **what** was built, **why**, and **which technology**
  it teaches, line by line where it matters.

Read the guide for the step first, then open the code next to it.

---

## Index

| Step | Plan phase | Guide | What you learn |
|---|---|---|---|
| 1 | Phase 0 — Foundations | [01-foundations.md](01-foundations.md) | Monorepo layout, Maven wrapper, `pom.xml`, parent POM and BOMs, lifecycle phases and plugins, Spring Boot auto-configuration, embedded Tomcat, Actuator health, Spring Modulith modules and the boundary test, JUnit 5 + MockMvc |
| 2 | Phase 0 — Foundations | _planned_ | Developer workflow: formatting, CI pipeline, bootstrap script, local infrastructure |
| 3 | Phase 1 — Core domain | _planned_ | The canonical state catalogue, pure state machines in Java, unit and property-based tests (jqwik) |
| 4 | Phase 1 — Core domain | _planned_ | PostgreSQL 18 + PostGIS in Docker, Flyway migrations, persistence with Spring, integration tests with Testcontainers |
| 5 | Phase 1 — Core domain | _planned_ | `Money` value type, double-entry ledger, zero-sum posting property test |
| 6 | Phase 1 — Core domain | _planned_ | Identity: OTP login, sessions, roles, Spring Security; audit events, Modulith event publication registry, idempotency filter |
| 7+ | Phase 2 — First slice | _planned_ | Trust flow (booking → order → custody → dual confirmation → lock), OpenAPI contract, Next.js web app |

The order may be adjusted as we go — this table is updated whenever a step is finished.

---

## Prerequisites on this machine

| Tool | Version found | Needed for |
|---|---|---|
| JDK | 27.0.1.1 (`java -version`) | running Maven and the app; the build compiles at Java 25 level |
| Maven | not on PATH — use `backend\mvnw.cmd` (Maven 3.9.16) | building and testing |
| Node.js | v26.15.1 | the Next.js web apps from Phase 2 |
| Docker | 29.10.2 | PostgreSQL, MinIO and mail catcher from Step 4 |
| Git | 2.53.0 | version control |

Everything else (Maven itself, all Java libraries) is downloaded by the Maven Wrapper on
first use and cached in `C:\Users\choua\.m2` (`wrapper\dists` for Maven, `repository`
for jars).

---

## Ground rules for every step

1. **One step at a time.** No step starts until the previous one is green.
2. **Every step ends with:** `.\mvnw.cmd test` passing, `.\mvnw.cmd spring-boot:run` working,
   and the step's guide written here.
3. **We keep the plan's decisions** (ADRs in [`../adr/`](../adr/README.md)) and write a new
   ADR whenever we change or add a significant decision. ADR 012 records the switch from
   the plan's Gradle tooling to Maven.
4. **Every new concept gets a short explanation** in the guide of the step that introduces it.

---

## Quick command reference (backend)

Run from `laundry-platform\backend`:

| Command | What it does |
|---|---|
| `.\mvnw.cmd test` | compiles and runs all tests |
| `.\mvnw.cmd test "-Dtest=ModularityTest"` | runs one test class only |
| `.\mvnw.cmd spring-boot:run` | starts the app on <http://localhost:8080> (stop with `Ctrl+C`) |
| `.\mvnw.cmd package` | tests + packages the executable jar |
| `.\mvnw.cmd clean` | deletes the build output directory |
| `.\mvnw.cmd clean package` | clean build + executable jar |
| `.\mvnw.cmd compile` | compiles main code only (no tests) |
| `.\mvnw.cmd dependency:tree` | prints the resolved dependency graph with versions |
| `.\mvnw.cmd help:effective-pom` | prints the POM after inheriting the Spring Boot parent |
| `.\mvnw.cmd --version` | prints the Maven and Java versions in use |

Add `-B` (e.g. `.\mvnw.cmd -B test`) for batch mode: plain log lines, no progress-bar
noise.

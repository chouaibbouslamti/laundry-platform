# ADR 016 - SQL-first persistence with Spring JDBC, Flyway and Testcontainers

- **Status:** Accepted
- **Date:** 2026-12-27
- **Plan reference:** Phase 1 items 1 and 3 (PostgreSQL 18 + PostGIS, baseline schema and
  migrations for every module, money/ledger schema, audit/outbox/idempotency tables);
  plan section 4 data and storage rules (one migration stream, explicit constraints,
  triggers); plan section 7 testing layers (integration tests against real PostgreSQL).

## Context

Step 3 produced pure state machines and immutable records with no framework code. Step 4
must store those aggregates in PostgreSQL 18 + PostGIS and prove the important
database rules (partial unique index, row locks, optimistic version, immutable locked
revisions) against a real database.

The plan also fixes concrete data rules: UUIDv7 identifiers, `timestamptz` UTC, exact
money as `numeric(12,2)` + three-letter currency, JSONB snapshots, PostgreSQL-specific
features (partial indexes, `CHECK` constraints, triggers, PostGIS `geography`). The
project is a modular monolith with module-prefixed tables and no cross-module access.

## Decision

1. **Spring JDBC with `JdbcClient`; no JPA/Hibernate.** The backend depends on
   `spring-boot-starter-jdbc` (HikariCP connection pool, transaction manager,
   `JdbcTemplate`/`JdbcClient`). Each module that owns persisted aggregates has:
   - row records and repository classes in `internal.persistence` (a repository is a
     `@Repository` with explicit SQL using `JdbcClient`, `RowMapper` mapping and
     `RETURNING` for generated/default columns);
   - small `@Service` classes in `internal.app` that define transaction boundaries:
     lock the row (`SELECT ... FOR UPDATE`), ask the Step 3 pure state machine for the
     next state, and save the result.
   The pure `internal.domain` packages remain free of Spring, JDBC and persistence
   annotations.
2. **Optimistic locking with an explicit `version` column.** Every mutable aggregate row
   has `version bigint NOT NULL DEFAULT 0`. Updates use
   `UPDATE ... SET ..., version = version + 1 ... WHERE id = :id AND version = :version`.
   If zero rows are affected the repository throws
   `com.laundry.shared.ConcurrentUpdateException`; the caller reloads and re-evaluates the
   command. Services also take a row lock (`SELECT ... FOR UPDATE`) for transitions where
   two commands could otherwise race, so the pure machine always sees the latest state.
3. **Flyway with one versioned SQL stream.** `spring-boot-starter-flyway` plus
   `flyway-database-postgresql` runs `classpath:db/migration` at application startup
   (and in the integration tests). Migrations are numbered `V001` ... and owned by one
   module each (except `V001`, extensions and shared tables). Applied migrations are never
   edited; every change is a new forward migration. Flyway checksums protect against
   accidental edits.
4. **Testcontainers against the same image as local development.**
   `spring-boot-testcontainers` + `testcontainers-postgresql` +
   `testcontainers-junit-jupiter` (versions from the Spring Boot BOM, Testcontainers
   2.0.5) start one throwaway `postgis/postgis:18-3.7` container per test JVM from
   `PostgresTestSupport`. Flyway migrates it once; Spring tests point at it with
   `@DynamicPropertySource`. No H2 or other in-memory substitute is used, because the
   rules under test are PostgreSQL-specific. Concurrency tests deliberately do **not**
   run inside a test-managed transaction.
5. **Configuration through environment variables.** `application.yml` defaults match
   `infra/compose.yaml` (`localhost:5433`, database/user `laundry`, local-only password
   from `.env.example`) and accept `DB_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`,
   `POSTGRES_USER`, `POSTGRES_PASSWORD` (or standard `SPRING_DATASOURCE_*`). No real
   secret is committed.
6. **Health includes the database.** Actuator's health endpoint now probes the datasource,
   so a successful `/actuator/health` in tests and in the Jenkins image smoke test also
   proves that the packaged application can connect and that the schema is migrated.

## Consequences

- SQL stays visible in code review; constraints, partial indexes and locks are used
  directly instead of being hidden behind ORM annotations or generated DDL.
- Mapping rows to/from domain records is a few lines per aggregate and can be unit-tested
  through the integration tests.
- No lazy loading, no session cache, no N+1 surprises; queries are explicit.
- Database-specific features (PostgreSQL 18 `uuidv7()`, PostGIS, partial indexes,
  PL/pgSQL triggers) are first-class.
- Integration tests need a running Docker engine and take tens of seconds longer than
  pure unit tests. They are still executed by the default `clean verify` gate and by
  Jenkins.
- Schema evolution is explicit: a new column needs a new migration, and changing an
  applied migration fails validation.

## Alternatives rejected

- **JPA/Hibernate with entity classes and `ddl-auto`.** Duplicates domain records as
  mutable entities, hides SQL, makes partial indexes/triggers/PostGIS awkward and risks
  lazy-loading and accidental update semantics. It conflicts with using pure records as
  the domain model.
- **jOOQ or Spring Data JDBC.** Viable later if SQL volume grows; at this stage
  `JdbcClient` is built into Spring and adds no code-generation step. Revisit if
  repository code becomes repetitive.
- **H2 or embedded PostgreSQL for tests.** Cannot prove PostGIS, `uuidv7()`, partial
  unique indexes or PL/pgSQL trigger behaviour. Testcontainers uses the real engine.
- **Running tests against the developer's local Compose database.** Tests would share
  state with development data and race each other; a per-JVM throwaway container is
  isolated and disposable.
- **`schema.sql` or manual SQL scripts without migrations.** No ordering, checksums or
  history across environments.

## Follow-ups

- Step 5 adds the `Money` value type, ledger posting service and zero-sum property test
  on top of `money_ledger_entries`.
- API layer maps `DataIntegrityViolationException` and `ConcurrentUpdateException` to
  stable `409 Conflict` problem responses.
- Application-role hardening and RLS (ADR 010) remain a separate security step.
- Evaluate jOOQ only if explicit SQL becomes a maintenance burden.

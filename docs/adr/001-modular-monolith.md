# ADR 001 — Modular monolith with Spring Modulith

- **Status:** Accepted
- **Date:** 2026-12-22
- **Plan reference:** Section 4, ADR 001 ("Tight transactions, small team")

## Context

The backend has clearly separable areas: identity, providers, booking, custody, money,
disputes, notifications and audit. A small team (three engineers) must keep tight
transactional consistency across them: locking an inventory revision and advancing the order
state, accepting a quotation and creating the order, and posting to the ledger must each
succeed or fail as one unit.

The product's trust value lives in those cross-area invariants. Splitting them across
network boundaries too early would turn simple database transactions into distributed
transactions, sagas and eventual consistency — bugs we cannot afford on custody and money.

At the same time, an unstructured monolith lets modules rot into a big ball of mud: one
package reaches into another's internals, and extraction later becomes a rewrite.

## Decision

One Spring Boot application, one deployable, one PostgreSQL database, organised as a
**modular monolith** enforced by **Spring Modulith**:

- Each module is a direct sub-package of `com.laundry` (`identity`, `provider`, `booking`,
  `fulfilment`, `custody`, `money`, `resolution`, `notification`, `audit`, `shared`).
- A module's **public contract** is the types in its package root. Everything under
  `internal/` is private.
- A module declares which other modules it may depend on through
  `@ApplicationModule(allowedDependencies = {...})`.
- Modules call each other only through public interfaces or domain events.
- `ModularityTest` calls `ApplicationModules.of(LaundryApplication.class).verify()` and
  fails the build on any forbidden import, cycle or access to another module's internals.

## Consequences

- Cross-module operations run in one local transaction — the custody, booking and money
  invariants stay simple and testable.
- One artefact to build, deploy, monitor and roll back. Local development needs no message
  broker or service mesh.
- Adding a module is a deliberate act: create the package, declare allowed dependencies,
  expose one interface and its events, pass the boundary test.
- A module can later be extracted into its own service without rewriting its domain code,
  because it never reaches into another module's tables or internals.
- The discipline depends on the boundary test staying green — it is the first test we run
  and never disable.

## Rejected options

- **Microservices** — distributed transactions across custody, orders and money; an order
  of magnitude more operations for a three-person team and under 200 providers in year one.
- **Unstructured monolith (layered packages by technical type)** — controllers, services and
  repositories in top-level folders; nothing stops booking code from writing custody tables,
  and the structure erodes under deadline pressure.
- **Modular monolith without automated enforcement** — works only while everyone remembers
  the rules; the first tired pull request breaks them.

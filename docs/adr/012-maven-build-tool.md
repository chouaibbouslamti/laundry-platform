# ADR 012 — Maven as the backend build tool

- **Status:** Accepted
- **Date:** 2026-12-23
- **Amends:** ADR 002 (build-tooling detail only; Java 25 LTS and Spring Boot 4.2.1 stay)

## Context

The plan's tooling section chooses Gradle with the Kotlin DSL, and Step 1 was first
built with Gradle 9.9.4 on that basis. The project owner then asked for **Maven instead**:
Maven is the build tool they want to use and learn, it was used by the earlier scaffold,
and it covers every backend need here (Spring Boot parent, BOM imports, compiler and
test plugins, executable jar, local run). The architecture — modular monolith, Spring
Modulith boundaries, Java 25 — does not depend on the build tool.

## Decision

- Use **Apache Maven 3.9.16** through the repository's **Maven Wrapper**
  (`backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties`).
- `backend/pom.xml` inherits from `spring-boot-starter-parent:4.2.1` (dependency and
  plugin management) and imports `spring-modulith-bom:2.2.0` with
  `<type>pom</type><scope>import</scope>` in `<dependencyManagement>`.
- Java 25 stays the compile level: `maven-compiler-plugin` with `<release>25</release>`,
  `<parameters>true</parameters>` and `-Xlint:all`.
- `spring-boot-maven-plugin` provides `spring-boot:run` and the `repackage` execution
  that produces the executable jar during `package`.
- Build output defaults to `backend/target/`. A user-level `~/.m2/settings.xml` profile
  may override the `laundry.localBuildDir` property on machines where synced folders
  (OneDrive) lock files during `clean`; no machine-specific path is committed.
- Remove the Gradle build scripts, wrapper and `gradle.properties`.

## Consequences

- Commands are `.\mvnw.cmd test`, `.\mvnw.cmd spring-boot:run`, `.\mvnw.cmd package`
  (and the POSIX equivalents without `.cmd`).
- The version catalog (`libs.versions.toml`) is gone; versions live in `pom.xml`
  (parent version, `spring-modulith.version`, plugin versions managed by the parent).
- No Gradle daemon or build cache; each Maven run starts its own JVM, with downloaded
  libraries cached in `~/.m2/repository`. Repeated test runs take ~15-30 s here.
- The plan's tooling line ("Gradle and pnpm") no longer matches the repository for the
  backend; all other decisions in ADRs 001 and 002 are unchanged.
- CI, bootstrap and devcontainer steps will invoke the Maven wrapper.

## Rejected options

- **Keep Gradle** — works and is what the plan wrote, but the project owner chose Maven.
- **Maven without the wrapper** — needs Maven installed and lets developers run
  different versions; the wrapper pins Maven 3.9.16.
- **Keep both builds** — two build systems to maintain, document and run in CI for no gain.

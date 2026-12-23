# ADR 002 — Java 25 LTS and Spring Boot 4.2

- **Status:** Accepted (amended by [ADR 012](012-maven-build-tool.md) for the build tool
  only: Maven replaces the plan's Gradle; every Java and Spring Boot decision below stands)
- **Date:** 2026-12-22
- **Plan reference:** Section 4, ADR 002 ("Supported backend")

## Context

Both earlier plans pinned Spring Boot 3.5. Open-source support for Spring Boot 3.5 ended in
June 2026, so building on it means starting on a line that no longer receives free security
patches.

The backend should start on a supported line and stay on one: Java's LTS cadence and Spring
Boot's minor releases now move several times a year, and a three-person team cannot afford
surprise upgrades.

## Decision

- **Java 25 LTS** as the source level (`<release>25</release>` on `maven-compiler-plugin`,
  passed to `javac` as `--release 25`).
- **Spring Boot 4.2.1** (latest patch of the 4.2 line at the time of writing) with the
  matching **Spring Modulith 2.2.0** BOM. Spring Modulith 2.2.0 is built against Spring
  Boot 4.2.
- Versions are declared once in `backend/pom.xml` (the Spring Boot parent version and
  the `spring-modulith.version` property, with the build tool decision recorded in
  [ADR 012](012-maven-build-tool.md)); dependency lines carry no versions. Upgrades are a
  one-line change there.
- Patch and minor upgrades arrive through automated pull requests (Renovate, from Step 2),
  waiting 14 days for non-security releases; critical vulnerabilities are patched within
  48 hours, high within 7 days.

**Note on this machine:** it has JDK 27 installed, not JDK 25. Maven runs on JDK 27 and
compiles with `--release 25`, so the code is limited to the Java 25 language level and API
and stays portable to a JDK 25 toolchain in CI or production.

## Consequences

- The project starts on a supported Spring Boot line and a current LTS.
- We depend on Spring Boot 4's module layout (for example `spring-boot-starter-webmvc`,
  and test annotations under `org.springframework.boot.webmvc.test.autoconfigure`).
- Using `--release` prevents accidental use of JDK 26/27 APIs; if a future feature needs a
  newer JDK, it must be a deliberate ADR and a toolchain bump.
- Spring Modulith's release cadence is tied to Spring Boot minors, so upgrading Spring Boot
  means upgrading Spring Modulith in the same pull request.

## Rejected options

- **Spring Boot 3.5** — no free security patches after June 2026.
- **Spring Boot 4.2.0** — first release of the line; 4.2.1 is the current patch.
- **Compiling at Java 27 (the installed JDK)** — would silently bind the code to the
  newest JDK; the plan fixes Java 25 LTS for predictability.

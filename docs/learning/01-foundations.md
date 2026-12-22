# Step 1 — Foundations: repository skeleton, Spring Boot and Spring Modulith

> **Plan phase:** Phase 0 — *Foundations* (items 1 and 3: monorepo + module skeleton with
> the boundary test, and a deployable health endpoint).
> **What exists at the end of this step:** a monorepo skeleton, a Spring Boot 4.2.1
> application on Java 25 level, ten Spring Modulith module placeholders whose boundaries are
> enforced by a test, an Actuator health endpoint, and four green tests.
> **What does not exist yet (on purpose):** database, business logic, REST endpoints, web
> apps. They arrive in later steps.

---

## 1. Why this step exists

The plan opens with:

> Build a web-first modular monolith that proves one thing first: who held which items, in
> what condition, from collection to return.

Before writing a single line of that logic we need the **skeleton it will live in**:

- a repository with a clear home for every future part (`backend/`, `apps/`, `docs/`, ...);
- a build that compiles, tests and packages the backend reproducibly;
- a running Spring Boot application with one endpoint we can call (the **health probe**);
- the ten module boundaries of the architecture already declared and **checked by a test**,
  so the structure cannot rot later under deadline pressure.

That is exactly Phase 0, items 1 and 3 of the plan. Nothing more.

---

## 2. The big picture

### 2.1 What is a "modular monolith"?

One application, one process, one database — but internally divided into **modules** with
explicit boundaries:

- Each module hides its implementation (`internal/`).
- A module exposes a small public package root (its API) and domain events.
- A module may only call the modules it is allowed to depend on.
- All modules are compiled, tested and deployed together.

```
                     ┌─────────────────────────────────────────────┐
  Browser / curl ──▶ │  Spring Boot app (embedded Tomcat :8080)    │
                     │                                             │
                     │  notification, audit  (listen to events)    │
                     │        ▲        ▲        ▲                  │
                     │  resolution ─▶ money ─▶ fulfilment ─▶ booking ─▶ provider ─▶ identity
                     │                 │           │            │                 │
                     │                 └──── custody ┘            └───── shared ◀──┘
                     └─────────────────────────────────────────────┘
                                    │
                                    ▼
                        PostgreSQL 18 + PostGIS (Phase 1)
```

The allowed dependencies (from section 4 of the plan) are written in code as
`@ApplicationModule(allowedDependencies = {...})` on each module, and `ModularityTest`
fails the build if anyone breaks them. We will add classes to these modules step by step;
the arrows become real when code starts calling other modules.

### 2.2 The ten modules of the plan

| Module | Owns | May depend on (besides `shared`) |
|---|---|---|
| `shared` | `Money`, `CurrencyCode`, clock, problem-detail errors, file-store port, feature flags. No business rules. | _nothing_ (it is *open* for everyone to use) |
| `identity` | users, roles, sessions, addresses | _nothing_ |
| `provider` | provider profile, verification, catalog, pricing rules, search | `identity` |
| `booking` | requests, quotations | `identity`, `provider` |
| `fulfilment` | orders, transport legs, processing steps, holds | `identity`, `booking` |
| `custody` | custody records, inventory + immutable revisions, evidence, return inspection | `identity`, `booking`, `fulfilment` |
| `money` | payments, double-entry ledger, commission | `identity`, `fulfilment` |
| `resolution` | disputes, compensation, reviews | `identity`, `fulfilment`, `custody`, `money` |
| `notification` | inbox, chat, push/SMS/email | all domain modules (it reacts to their events) |
| `audit` | append-only audit trail | all domain modules (it records their events) |

`notification` and `audit` sit at the top: they depend on domain modules, but **no module
may depend on them**. That is what keeps the graph acyclic.

---

## 3. The repository layout

```
laundry-platform/
├── README.md              short entry point, links here
├── .gitignore .editorconfig .gitattributes .env.example
├── backend/               ← the only code that exists after Step 1
├── apps/                  README only: Next.js apps arrive in Phase 2
├── packages/              README only: generated API client, shared UI, i18n
├── contracts/             README only: openapi.yaml, event schemas
├── infra/                 README only: Compose, Caddy, OpenTofu, dashboards
├── scripts/               README only: bootstrap, seed, backup, restore
└── docs/
    ├── adr/               Architecture Decision Records (001, 002 written)
    └── learning/          this guide series
```

Why a **monorepo**? The plan's ADR 003 keeps one web codebase, one API contract and one
artifact per environment; a monorepo means backend, API contract and web clients change in
the same pull request, so they can never drift apart.

Why do `apps/`, `packages/`, ... contain only a README now? To make the destination visible
without building ahead of the plan. Each README says what will live there and when.

> **Side note:** the sibling folder `laundry-marketplace/` (Maven, Thymeleaf, MongoDB) is
> the earlier scaffold built from a different specification. It was left untouched. This
> repository is the clean implementation of the audited plan.

---

## 4. The tools: JDK, Java 25 level, Gradle

### 4.1 JDK 27 runs the build, Java 25 is the language level

`java -version` on this machine reports **JDK 27.0.1.1**. The plan (ADR 002) fixes the
source level at **Java 25 LTS**. In `backend/build.gradle.kts`:

```kotlin
tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all"))
}
```

`options.release = 25` passes `--release 25` to `javac`. It does three things at once:

1. accepts only Java 25 **language syntax** (no Java 26/27-only syntax);
2. compiles against the **JDK 25 API signatures**, so calling a method that was added in
   JDK 26/27 is a compile error;
3. emits Java 25 **bytecode** (class file major version 69 — you can verify it by reading
   bytes 6–7 of any compiled `.class` file).

So the JVM that runs Gradle and the app is 27, but the code is guaranteed to stay
compatible with a JDK 25 toolchain (CI, production). `-parameters` keeps method parameter
names in the bytecode (Spring uses them for binding); `-Xlint:all` turns on all compiler
warnings so we see them early.

### 4.2 Gradle and the wrapper

Gradle is our **build tool**. It resolves dependencies, compiles, runs tests, packages the
jar and starts the app. Gradle is *not* installed on this machine — and it does not need to
be, because the repository ships the **Gradle wrapper**:

| File | Role |
|---|---|
| `backend/gradlew` | shell script for macOS/Linux |
| `backend/gradlew.bat` | script for Windows |
| `backend/gradle/wrapper/gradle-wrapper.properties` | says **which Gradle version** to download (`distributionUrl`) |
| `backend/gradle/wrapper/gradle-wrapper.jar` | tiny bootstrap program that downloads and runs that Gradle |

Running `.\gradlew.bat test` does: start `gradle-wrapper.jar` → download Gradle 9.9.4 into
`C:\Users\choua\.gradle\wrapper\dists` if missing → run the `test` task with it. Everyone
on the project therefore uses the exact same Gradle version.

> **On this machine:** the download from `services.gradle.org` was extremely slow, so the
> official zip was fetched from a mirror, checked against Gradle's published SHA-256
> checksum (`b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`), and
> pre-seeded into the wrapper cache. The wrapper still does its normal job from then on.

### 4.3 What is a Gradle task?

A build is a set of **tasks** with dependencies between them. The most useful ones here:

| Task | Depends on | Result |
|---|---|---|
| `compileJava` | — | `.class` files in `classes/java/main` |
| `test` | `compileTestJava` | runs JUnit tests, reports in `reports/tests/test` |
| `bootRun` | `classes` | starts the app with embedded Tomcat on port 8080 |
| `bootJar` | `classes` | executable jar `laundry-backend-0.0.1-SNAPSHOT.jar` |
| `build` | `test` + `bootJar` + ... | full build |

Gradle keeps a **daemon** (a background JVM) alive between commands so repeated builds
are fast; `.\gradlew.bat --stop` stops it.

### 4.4 `settings.gradle.kts` and `build.gradle.kts`

Gradle build scripts are written in **Kotlin DSL** (`.gradle.kts`), which gives IDE
completion and real compilation errors — unlike Maven's XML. Two files:

**`backend/settings.gradle.kts`** — settings for the whole build:

```kotlin
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral() }
}

rootProject.name = "laundry-backend"
```

- `pluginManagement` says where **plugins** are downloaded from.
- `dependencyResolutionManagement` says where **libraries** come from (Maven Central) and
  `FAIL_ON_PROJECT_REPOS` forbids individual build scripts from adding other repositories —
  one place to configure, one place to audit.
- `rootProject.name` names the project.

**`backend/build.gradle.kts`** — what the project is and needs:

```kotlin
plugins {
    java                                   // Java compilation, tests, jar
    alias(libs.plugins.spring.boot)        // the Spring Boot Gradle plugin 4.2.1
}

group = "com.laundry"
version = "0.0.1-SNAPSHOT"
```

The Spring Boot plugin adds the `bootRun` and `bootJar` tasks and makes an executable,
self-contained "fat jar" (jar + all dependencies + embedded Tomcat).

### 4.5 Version catalog and BOMs: versions live in exactly one place

**`backend/gradle/libs.versions.toml`** is Gradle's **version catalog**:

```toml
[versions]
spring-boot = "4.2.1"
spring-modulith = "2.2.0"

[libraries]
spring-boot-starter-webmvc = { module = "org.springframework.boot:spring-boot-starter-webmvc" }
spring-boot-bom = { module = "org.springframework.boot:spring-boot-dependencies", version.ref = "spring-boot" }
...

[plugins]
spring-boot = { id = "org.springframework.boot", version.ref = "spring-boot" }
```

Gradle turns this file into a type-safe `libs` accessor: `spring-boot-starter-webmvc`
becomes `libs.spring.boot.starter.webmvc`, `spring-boot` plugin becomes
`libs.plugins.spring.boot`. Bumping Spring Boot means editing one line in this file.

Notice the library entries carry **no version** (except the BOM itself). That comes from the
BOM — a **Bill of Materials**, imported in `build.gradle.kts` with `platform(...)`:

```kotlin
dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(platform(libs.spring.modulith.bom))

    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.modulith.starter.core)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.modulith.starter.test)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

A BOM is a list of "group:artifact → known-good version" entries. `spring-boot-dependencies`
pins Spring Framework, Jackson, Tomcat, JUnit, AssertJ and hundreds more to versions tested
together. Spring Modulith's BOM pins all `org.springframework.modulith:*` artifacts.
That is why `spring-boot-starter-webmvc` needs no `:4.2.1` after it.

### 4.6 Starters — dependency bundles with auto-configuration

A **starter** is an empty jar whose POM pulls in a bundle of libraries. The ones we use:

| Starter | Brings | Used for |
|---|---|---|
| `spring-boot-starter-webmvc` | Spring MVC, embedded **Tomcat**, JSON (Jackson) | serving HTTP |
| `spring-boot-starter-actuator` | health, info, metrics endpoints | health probe, operations |
| `spring-modulith-starter-core` | Spring Modulith core, API, annotation processor, `Moments` | module verification, events, documentation |
| `spring-boot-starter-test` | JUnit 5, AssertJ, Mockito, Spring Test | tests |
| `spring-boot-starter-webmvc-test` | MockMvc test support for the web layer | testing HTTP without a real port |
| `spring-modulith-starter-test` | Modulith test support + ArchUnit | the boundary test |

> **Spring Boot 4 note:** Boot 4 split its starters by web stack. The MVC starter is now
> `spring-boot-starter-webmvc` (not the old `spring-boot-starter-web`), and web test
> annotations such as `@AutoConfigureMockMvc` live in
> `org.springframework.boot.webmvc.test.autoconfigure`.

### 4.7 The OneDrive build-directory override

The project sits inside a OneDrive folder. On Windows, OneDrive briefly locks freshly
written files while syncing, so Gradle intermittently failed with *"Unable to delete
directory build/..."*. The fix is three lines at the top of `build.gradle.kts`:

```kotlin
providers.gradleProperty("laundry.localBuildDir").orNull?.let { dir ->
    layout.buildDirectory.set(file(dir))
}
```

and a **user-level** `C:\Users\choua\.gradle\gradle.properties` (never committed):

```properties
laundry.localBuildDir=C:/Users/choua/AppData/Local/laundry-platform-build/backend
```

On this machine all build output (`classes`, `reports`, jars) goes to that local folder;
on CI or any normal machine `laundry.localBuildDir` is unset and Gradle uses the standard
`backend/build/`. `build/spring-modulith-docs/` mentioned later therefore lives at
`C:\Users\choua\AppData\Local\laundry-platform-build\backend\spring-modulith-docs\` here.

---

## 5. Spring Boot: what the framework does for you

### 5.1 The entry point

`backend/src/main/java/com/laundry/LaundryApplication.java`:

```java
@SpringBootApplication
public class LaundryApplication {
    public static void main(String[] args) {
        SpringApplication.run(LaundryApplication.class, args);
    }
}
```

`@SpringBootApplication` is three annotations in one:

1. **`@SpringBootConfiguration`** — marks this as the configuration class of the app.
2. **`@ComponentScan`** — scans the package of this class (`com.laundry`) and every
   sub-package for Spring components (`@Component`, `@Service`, `@Controller`, ...) and
   registers them as **beans** in the application context.
3. **`@EnableAutoConfiguration`** — Spring Boot's "convention over configuration": it looks
   at what is on the classpath and in `application.yml`, and configures sensible beans.
   Because `spring-boot-starter-webmvc` is present, Boot creates an embedded Tomcat, the
   Spring MVC `DispatcherServlet`, JSON converters, etc. Because Actuator is present, it
   maps `/actuator/health` and `/actuator/info`.

The root package `com.laundry` matters: modular monolith modules are the **direct
sub-packages** of the package containing the `@SpringBootApplication` class. If you moved
`LaundryApplication` into `com.laundry.web`, the modules would be detected differently.

### 5.2 Configuration: `application.yml`

`backend/src/main/resources/application.yml` is Boot's configuration file (YAML turns into
environment properties):

```yaml
spring:
  application:
    name: laundry-backend

server:
  port: ${SERVER_PORT:8080}
  error:
    include-stacktrace: never
    include-message: never

management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      probes:
        enabled: true
      show-details: never
```

- `${SERVER_PORT:8080}` reads the environment variable `SERVER_PORT`, or `8080` if it is
  not set. This is how the same jar is configured differently in each environment — never
  by editing code.
- `error.*` keeps stack traces and exception messages out of HTTP error responses.
- `management.*` exposes **only** `health` and `info`. Actuator has many more endpoints;
  `/actuator/env` returned **404** when we checked.
- `probes.enabled: true` adds the Kubernetes-style `liveness` and `readiness` groups,
  which a load balancer or container platform can call.

### 5.3 Running it

```
cd backend
.\gradlew.bat bootRun
```

Startup log (abridged, from the actual run):

```
  .   ____          _            __ _ _
 :: Spring Boot ::                (v4.2.1)
... Starting LaundryApplication using Java 27.0.1.1 ...
... Tomcat initialized with port 8080 (http)
... Starting service [Tomcat]
... Tomcat started on port 8080 (http) with context path '/'
... Exposing 2 endpoints beneath base path '/actuator'
... Started LaundryApplication in 4.487 seconds
```

Then, from another terminal:

```
> curl.exe -s http://localhost:8080/actuator/health
{"groups":["liveness","readiness"],"status":"UP"}
```

`status: "UP"` means the application context started and every registered health indicator
is healthy. In later steps this endpoint will also report the database, object storage and
other dependencies. It is the first thing CI, Docker and Caddy will call to decide whether
the app is alive — which is why the plan makes a health endpoint the first deployable
artifact.

---

## 6. Spring Modulith: boundaries that a test can enforce

### 6.1 What a module is

Open any `package-info.java` at the root of a module — for example
`backend/src/main/java/com/laundry/custody/package-info.java`:

```java
/**
 * Custody: the trust core of the product.
 * ...
 */
@ApplicationModule(
        displayName = "Custody",
        allowedDependencies = {"identity", "booking", "fulfilment", "shared"})
package com.laundry.custody;

import org.springframework.modulith.ApplicationModule;
```

- The module is the package `com.laundry.custody`.
- **Public API** = classes directly in `com.laundry.custody` (`CustodyApi`,
  `InventoryLocked` in later steps). That is the only part other modules may use.
- **Internals** = everything below, by convention under `com.laundry.custody.internal`.
  Spring Modulith does **not** expose nested packages to other modules; a reference to
  `com.laundry.custody.internal.CustodyRecord` from another module is a violation.
- `allowedDependencies` is the complete whitelist of modules this module may import from.
- `shared` is declared `type = ApplicationModule.Type.OPEN`, so every module may use it,
  and its own `allowedDependencies = {}` forbids it from importing any domain module.

The package root + `internal/` convention is the same for all ten modules. For now the
`internal` packages contain only a `package-info.java`; later they will hold controllers
(`internal/web`), application services (`internal/app`), domain model (`internal/domain`)
and persistence (`internal/persistence`) exactly as drawn in section 5 of the plan.

### 6.2 The boundary test

`backend/src/test/java/com/laundry/ModularityTest.java`:

```java
private static final ApplicationModules MODULES =
        ApplicationModules.of(LaundryApplication.class);

@Test
void boundaryRulesHold() {
    MODULES.verify();
}
```

`ApplicationModules.of(...)` scans the compiled classes and builds the module model.
`verify()` then checks, for every class in every module:

1. it only references classes from its own module, `java.*`, libraries, or modules in its
   `allowedDependencies`;
2. it never references another module's non-exposed (nested / internal) types;
3. the module graph has **no cycles**.

If any rule is broken, `verify()` throws `Violations` and the test fails — the build stops.

Three tests in the class:

| Test | What it proves |
|---|---|
| `containsThePlannedModules()` | the ten modules of the plan are detected (`getBasePackage().getName()` returns `com.laundry.custody`, ...) |
| `boundaryRulesHold()` | `verify()` passes: no forbidden dependency, no cycle, no internal leak |
| `writesModuleDocumentation()` | generates PlantUML/C4 diagrams of modules into `spring-modulith-docs/` (in this machine: under `C:\Users\choua\AppData\Local\laundry-platform-build\backend\spring-modulith-docs\`) |

Right now `components.puml` is empty of arrows because modules contain no code that calls
each other yet. As soon as custody calls fulfilment in a later step, the arrow appears in
the generated diagram automatically.

### 6.3 See it fail (the most important exercise)

A test you have never seen fail is a test you do not trust. During Step 1 the boundary was
deliberately broken: a public class `CustodyProbe` was added in `com.laundry.custody`, and
`provider` (whose allowed list is only `identity` and `shared`) was made to call it. The
test failed with:

```
org.springframework.modulith.core.Violations: - Module 'provider' depends on module
'custody' via com.laundry.provider.internal.Sneaky -> com.laundry.custody.CustodyProbe.
Allowed targets: identity, shared.
```

The probe files were then deleted and the build was green again. You can reproduce this in
two minutes (see exercises at the end).

**Why this matters:** the plan calls this "boundaries that hold" — the structure is not a
diagram in a wiki that silently drifts; a wrong import fails the build on every machine.

---

## 7. The tests of this step

Both test classes live in `backend/src/test/java/com/laundry/`.

### 7.1 `ApplicationSmokeTest` — does the real context boot and answer?

```java
@SpringBootTest
@AutoConfigureMockMvc
class ApplicationSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointIsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
```

- `@SpringBootTest` starts the **whole** Spring application context for the test (same
  auto-configuration as the real app), on a random port or with a mock web environment.
- `@AutoConfigureMockMvc` adds `MockMvc`, a test client that calls the web layer directly
  without opening a real network port.
- `perform(get(...))` sends `GET /actuator/health`, then two **AssertJ-style** expectations
  check the HTTP status is 200 and the JSON field `status` equals `"UP"`.

It catches broken auto-configuration, bad `application.yml`, a corrupted module skeleton
and missing Actuator wiring — before anyone deploys.

### 7.2 `ModularityTest` — the boundary test, described in section 6.

### 7.3 Running them

```
> .\gradlew.bat test --rerun-tasks --console=plain
...
> Task :test

ApplicationSmokeTest > healthEndpointIsUp() PASSED

ModularityTest > boundaryRulesHold() PASSED

ModularityTest > containsThePlannedModules() PASSED

ModularityTest > writesModuleDocumentation() PASSED

BUILD SUCCESSFUL
```

Test framework: **JUnit 5** (Jupiter) runs the tests through the Gradle `test` task; the
HTML report is written to `reports/tests/test/index.html`; XML results are in
`test-results/test/`. `--rerun-tasks` forces tasks to run again even if Gradle thinks
nothing changed (otherwise it prints `UP-TO-DATE`).

---

## 8. What was verified at the end of Step 1

| Check | Result |
|---|---|
| `.\gradlew.bat test --rerun-tasks` | 4 tests passed (`ApplicationSmokeTest` ×1, `ModularityTest` ×3) |
| Deliberately forbidden import | build fails with the violation message in section 6.3 |
| `.\gradlew.bat bootRun` + `curl /actuator/health` | HTTP 200 `{"groups":["liveness","readiness"],"status":"UP"}` |
| `curl /actuator/info` | HTTP 200 |
| `curl /actuator/env` | HTTP 404 (not exposed) |
| `.\gradlew.bat bootJar` | produces `laundry-backend-0.0.1-SNAPSHOT.jar` (~27 MB fat jar) |
| Compiled class version | major 69 = Java 25 bytecode |

---

## 9. What comes next

**Step 2 — developer workflow (Phase 0, item 2):** formatting, the CI pipeline on GitHub
Actions (the same command locally and in CI), a bootstrap script that checks prerequisites
and starts what is needed, and a Dockerfile for the backend jar.

Then **Step 3** writes the canonical state catalogue and the pure state machines in Java
with property-based tests — you will meet `jqwik`, invariants and why state machines are
pure functions. Step 4 brings PostgreSQL + PostGIS in Docker, Flyway migrations and
Testcontainers.

---

## 10. Exercises

1. **Run everything.** From `backend/`, run `.\gradlew.bat test`, then
   `.\gradlew.bat bootRun`, open <http://localhost:8080/actuator/health> in a browser, stop
   with `Ctrl+C`.
2. **Break a boundary on purpose.**
   - Create `backend/src/main/java/com/laundry/custody/CustodyProbe.java`:
     `package com.laundry.custody; public final class CustodyProbe { public static String hi() { return "hi"; } }`
   - Create `backend/src/main/java/com/laundry/provider/internal/Sneaky.java` calling
     `CustodyProbe.hi()`.
   - Run `.\gradlew.bat test --tests "com.laundry.ModularityTest"`. Read the violation
     message: which module, which file, which allowed targets?
   - Delete both files and confirm the build is green again.
3. **A second boundary rule.** Put a class in `com.laundry.custody.internal` and try to
   use it from `com.laundry.fulfilment` (even though `fulfilment` cannot depend on custody
   anyway, try from `resolution`, which may use custody's public root). What does the
   violation say about "non-exposed" types?
4. **Change the port from the environment.** In PowerShell:
   `$env:SERVER_PORT=9090; .\gradlew.bat bootRun`, then call
   `http://localhost:9090/actuator/health`. Remove the variable afterwards.
5. **Read the docs** (official, free):
   - Spring Boot reference — <https://docs.spring.io/spring-boot/>
   - Spring Modulith reference — <https://docs.spring.io/spring-modulith/reference/>
   - Gradle user manual (Kotlin DSL, wrapper) — <https://docs.gradle.org/current/userguide/userguide.html>

---

## 11. Glossary

| Term | Meaning |
|---|---|
| **JDK / JVM** | Java Development Kit (compiler + runtime + tools) / Java Virtual Machine that runs bytecode |
| **`--release 25`** | javac flag that compiles at Java 25 syntax, API and bytecode level regardless of the JDK running it |
| **Gradle wrapper** | `gradlew` + `gradle-wrapper.jar` + properties: downloads and runs a pinned Gradle version |
| **Task** | A unit of build work in Gradle (`test`, `bootRun`, `bootJar`, ...) |
| **Kotlin DSL** | Kotlin-based build script language (`*.gradle.kts`) |
| **Version catalog** | `gradle/libs.versions.toml`: one place for versions exposed as the `libs` accessor |
| **BOM / platform** | Bill of Materials: a POM that pins compatible versions; imported with `platform(...)` |
| **Starter** | A dependency bundle that brings libraries plus Spring Boot auto-configuration |
| **Bean** | An object created and managed by the Spring application context |
| **Component scan** | Automatic discovery of Spring beans under the application's root package |
| **Auto-configuration** | Spring Boot creating beans from what it finds on the classpath and in configuration |
| **Embedded Tomcat** | The web server packaged inside the application; no separate server installation |
| **Actuator** | Spring Boot module exposing operational endpoints such as `/actuator/health` |
| **Module (Modulith)** | A direct sub-package of the application root package, with public root and hidden internals |
| **`@ApplicationModule`** | Annotation on `package-info.java` declaring the module's name and allowed dependencies |
| **Named interface** | (later) a nested package explicitly exposed to other modules |
| **Boundary test** | `ModularityTest`: `ApplicationModules.of(...).verify()` |
| **Smoke test** | A quick test proving the application starts and its most basic path works |
| **MockMvc** | Spring test client that sends HTTP requests through the MVC stack without a real port |
| **ADR** | Architecture Decision Record — a short note recording one decision, its context, consequences and rejected options |

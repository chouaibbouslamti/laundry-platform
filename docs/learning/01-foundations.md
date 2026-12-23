# Step 1 — Foundations: repository skeleton, Spring Boot and Spring Modulith

> **Plan phase:** Phase 0 — *Foundations* (items 1 and 3: monorepo + module skeleton with
> the boundary test, and a deployable health endpoint).
> **What exists at the end of this step:** a monorepo skeleton, a Spring Boot 4.2.1
> application on Java 25 level, ten Spring Modulith module placeholders whose boundaries are
> enforced by a test, an Actuator health endpoint, and four green tests.
> **What does not exist yet (on purpose):** database, business logic, REST endpoints, web
> apps. They arrive in later steps.
> **Build tool note:** the plan chose Gradle; after Step 1 the project owner asked for
> **Maven instead**. This guide documents the Maven build now in the repository (see
> [ADR 012](../adr/012-maven-build-tool.md)). Java 25 and Spring Boot 4.2.1 are unchanged.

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
│   ├── pom.xml            Maven project model
│   ├── mvnw mvnw.cmd      Maven Wrapper scripts (POSIX / Windows)
│   ├── .mvn/wrapper/      wrapper properties: which Maven version to download
│   └── src/               main code, application.yml, tests
├── apps/                  README only: Next.js apps arrive in Phase 2
├── packages/              README only: generated API client, shared UI, i18n
├── contracts/             README only: openapi.yaml, event schemas
├── infra/                 README only: Compose, Caddy, OpenTofu, dashboards
├── scripts/               README only: bootstrap, seed, backup, restore
└── docs/
    ├── adr/               Architecture Decision Records (001, 002, 012 written)
    └── learning/          this guide series
```

Why a **monorepo**? The plan's ADR 003 keeps one web codebase, one API contract and one
artifact per environment; a monorepo means backend, API contract and web clients change in
the same pull request, so they can never drift apart.

Why do `apps/`, `packages/`, ... contain only a README now? To make the destination visible
without building ahead of the plan. Each README says what will live there and when.

> **Side note:** the earlier `laundry-marketplace/` scaffold (Maven, Thymeleaf, MongoDB) is
> a separate, unrelated project. This repository is the clean implementation of the
> audited plan.

---

## 4. The tools: JDK, Java 25 level, Maven

### 4.1 JDK 27 runs the build, Java 25 is the language level

`java -version` on this machine reports **JDK 27.0.1.1**. The plan (ADR 002) fixes the
source level at **Java 25 LTS**. In `backend/pom.xml`:

```xml
<properties>
    <java.version>25</java.version>
</properties>

<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <release>25</release>
        <parameters>true</parameters>
        <compilerArgs>
            <arg>-Xlint:all</arg>
        </compilerArgs>
    </configuration>
</plugin>
```

`<release>25</release>` makes the compiler plugin pass `--release 25` to `javac`. It does
three things at once:

1. accepts only Java 25 **language syntax** (no Java 26/27-only syntax);
2. compiles against the **JDK 25 API signatures**, so calling a method that was added in
   JDK 26/27 is a compile error;
3. emits Java 25 **bytecode** (class file major version 69 — you can verify it by reading
   bytes 6–7 of any compiled `.class` file).

So the JVM that runs Maven and the app is 27, but the code is guaranteed to stay compatible
with a JDK 25 toolchain (CI, production). `<parameters>true</parameters>` passes
`-parameters` and keeps method parameter names in the bytecode (Spring uses them for
binding); `-Xlint:all` turns on all compiler warnings so we see them early. Maven prints
what it used on the compile line:

```
[INFO] Compiling 21 source files with javac [debug parameters release 25] to ...
```

### 4.2 Maven and the wrapper

Maven is our **build tool**. It resolves dependencies, compiles, runs tests, packages the
jar and starts the app. Maven is *not* on this machine's PATH — and does not need to be,
because the repository ships the **Maven Wrapper**:

| File | Role |
|---|---|
| `backend/pom.xml` | the project: coordinates, parent, dependencies, plugins |
| `backend/mvnw` | wrapper script for macOS/Linux |
| `backend/mvnw.cmd` | wrapper script for Windows |
| `backend/.mvn/wrapper/maven-wrapper.properties` | says **which Maven version** to use and where to download it |

Current wrapper properties:

```properties
wrapperVersion=3.3.4
distributionType=only-script
distributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.zip
```

Running `.\mvnw.cmd test` does:

1. the wrapper script checks `C:\Users\choua\.m2\wrapper\dists\apache-maven-3.9.16`;
2. if missing, it downloads the Maven 3.9.16 zip from Maven Central and unpacks it there;
3. it runs `...\apache-maven-3.9.16\bin\mvn` with your arguments.

Everyone on the project therefore uses **Maven 3.9.16** without installing anything.
`only-script` means no `maven-wrapper.jar` is committed: the wrapper scripts (Maven Wrapper
3.3.4) handle the download themselves. The wrapper was generated once with
`mvn wrapper:wrapper -Dmaven=3.9.16`.

Downloaded **libraries** (Spring, Tomcat, JUnit, ...) go to a separate cache:
`C:\Users\choua\.m2\repository`. The first run downloads them; later runs are offline-fast.
Unlike Gradle, Maven has **no daemon**: each command starts a JVM, does the work and exits.
Dependencies are cached, so repeated test runs here take roughly 15–30 seconds.

### 4.3 Maven lifecycle, phases and direct goals

Maven organises work into **lifecycles** made of **phases**. The important one is the
default build lifecycle:

```
validate → compile → test → package → verify → install → deploy
```

Running a phase runs **every earlier phase too**; plugins attach **goals** to phases. A
goal can also be called directly (`plugin:goal` or its short prefix).

| Command | What Maven actually runs | Result |
|---|---|---|
| `.\mvnw.cmd compile` | `compiler:compile` | `.class` files in `<build dir>/classes` |
| `.\mvnw.cmd test` | compile, `compiler:testCompile`, `surefire:test` | tests run; reports in `<build dir>/surefire-reports` |
| `.\mvnw.cmd package` | everything up to `test`, then `jar:jar`, `spring-boot:repackage` | executable fat jar + original plain jar |
| `.\mvnw.cmd verify` | `package` + integration checks (none yet) | currently the same as `package` |
| `.\mvnw.cmd clean` | `clean:clean` (separate clean lifecycle) | build output directory is deleted |
| `.\mvnw.cmd spring-boot:run` | direct goal of the Spring Boot plugin (runs `test-compile` first) | app starts with embedded Tomcat on port 8080 |

Other useful switches:

- `-Dtest=ModularityTest` — Surefire runs only that test class. In PowerShell quote it:
  `.\mvnw.cmd test "-Dtest=ModularityTest"`.
- `-Dname=value` — sets a **user property** (overrides a POM property or configures a plugin).
- `-Pprofile` — activates a build profile.
- `-B` — batch mode: plain log lines, no progress-bar noise.
- `--version` — prints the Maven and Java versions in use.

Two diagnostic goals:

```powershell
.\mvnw.cmd dependency:tree      # every dependency actually resolved, with its version
.\mvnw.cmd help:effective-pom   # the merged POM: what Maven really sees after inheritance
```

### 4.4 `pom.xml`: the Project Object Model

`backend/pom.xml` is the whole build definition. The essential parts:

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.2.1</version>
    <relativePath/>
</parent>

<groupId>com.laundry</groupId>
<artifactId>laundry-backend</artifactId>
<version>0.0.1-SNAPSHOT</version>
<name>laundry-backend</name>
```

- **Coordinates** — `groupId` + `artifactId` + `version` identify the project; the jar is
  named `laundry-backend-0.0.1-SNAPSHOT.jar`.
- **`<parent>`** — instead of writing everything ourselves, we inherit from Spring Boot's
  **`spring-boot-starter-parent` 4.2.1**. The parent supplies:
  - dependency version management (its own parent is the `spring-boot-dependencies` BOM);
  - plugin version management (compiler 3.16.0, surefire 3.6.1, clean 3.5.0, ...);
  - sensible plugin configuration, including the `repackage` execution of
    `spring-boot-maven-plugin`.
  - `<relativePath/>` (empty) means "do not look for the parent in `../pom.xml`; fetch it
    from the repository".
- **`<properties>`** — named values used later with `${...}`: `java.version`,
  `spring-modulith.version`, and `laundry.localBuildDir` (section 4.7).
- **`<dependencyManagement>`** — versions for dependencies, without adding them yet
  (section 4.5).
- **`<dependencies>`** — the libraries the project actually uses (section 4.6).
- **`<build>`** — the output directory and the plugins to configure (section 4.4.1).

#### 4.4.1 Build plugins

```xml
<build>
    <directory>${laundry.localBuildDir}</directory>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-compiler-plugin</artifactId>
            <configuration>
                <release>25</release>
                <parameters>true</parameters>
                <compilerArgs><arg>-Xlint:all</arg></compilerArgs>
            </configuration>
        </plugin>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-surefire-plugin</artifactId>
            <configuration>
                <systemPropertyVariables>
                    <laundry.modulithDocsDir>${project.build.directory}/spring-modulith-docs</laundry.modulithDocsDir>
                </systemPropertyVariables>
            </configuration>
        </plugin>
        <plugin>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-maven-plugin</artifactId>
        </plugin>
    </plugins>
</build>
```

- **`maven-compiler-plugin`** — the Java 25 settings above.
- **`maven-surefire-plugin`** — the test runner. Besides running JUnit, it passes the
  `laundry.modulithDocsDir` system property to the forked test JVM. `ModularityTest` reads
  it so the generated PlantUML diagrams land in Maven's real build directory (which is
  redirected on this machine, section 4.7).
- **`spring-boot-maven-plugin`** — adds `spring-boot:run` and the `repackage` goal that
  replaces the plain jar with an executable **fat jar** (application classes + all
  dependency jars + Boot launcher). The original jar is kept as `.jar.original`.

### 4.5 Parent POM, BOMs and `dependencyManagement`: versions live in one place

A **BOM** (Bill of Materials) is a POM that contains only a "known-good versions" list:
`group:artifact` → version, for hundreds of libraries tested together. Spring Boot's BOM
pins Spring Framework, Jackson, Tomcat, JUnit, AssertJ, Mockito, ... Spring Modulith's BOM
pins all `org.springframework.modulith:*` artifacts.

Maven gives us those versions in two ways:

1. **Inheritance:** `spring-boot-starter-parent` is our `<parent>`, and it inherits from
   `spring-boot-dependencies`. Its `<dependencyManagement>` is therefore ours automatically.
2. **Import:** a BOM from another project can be imported into our own
   `<dependencyManagement>`:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.springframework.modulith</groupId>
            <artifactId>spring-modulith-bom</artifactId>
            <version>${spring-modulith.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

`<type>pom</type>` + `<scope>import</scope>` is a special case valid only inside
`<dependencyManagement>`: "merge that BOM's version list into mine". It does **not** add a
runtime dependency.

That is why every dependency below carries **no `<version>`**:

```xml
<dependencies>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.modulith</groupId>
        <artifactId>spring-modulith-starter-core</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-test</artifactId>
        <scope>test</scope>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webmvc-test</artifactId>
        <scope>test</scope>
    </dependency>
    <dependency>
        <groupId>org.springframework.modulith</groupId>
        <artifactId>spring-modulith-starter-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>
```

**Scopes** decide where a dependency is visible:

| Scope | Available in | Packaged in the jar? |
|---|---|---|
| default (`compile`) | compile, tests, runtime | yes |
| `test` | compile and run of tests only | no |
| `runtime` | runtime and tests, not compile | yes |
| `provided` | compile and tests, supplied at runtime | no |

If you need a version in a command, ask Maven instead of guessing:

```
> .\mvnw.cmd dependency:tree
...
[INFO] +- org.springframework.boot:spring-boot-starter-webmvc:jar:4.2.1:compile
[INFO] +- org.springframework.modulith:spring-modulith-starter-core:jar:2.2.0:compile
...
```

Bumping Spring Boot means editing the `<parent>` version; bumping Spring Modulith means
editing `<spring-modulith.version>` property. Everything aligned with them follows.

> **Coming from Gradle:** if you saw the first version of this repo, the mapping is:
> `build.gradle.kts` + `settings.gradle.kts` → `pom.xml`; version catalog `libs.versions.toml`
> and `platform(...)` → parent POM + `<dependencyManagement>` with BOM import; tasks
> (`test`, `bootRun`, `bootJar`) → phases/goals (`test`, `spring-boot:run`, `package`);
> `gradlew.bat` → `mvnw.cmd`; `~/.gradle` → `~/.m2`. Same Spring application, same
> dependency versions, different build engine.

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

### 4.7 Build output and the OneDrive override

Maven's normal build directory is `backend/target/` (`classes`, `test-classes`,
`surefire-reports`, the jar, generated docs). `.\mvnw.cmd clean` deletes it.

The repository sits inside a OneDrive folder on Windows. During this step `mvn clean`
failed with:

```
Failed to execute goal org.apache.maven.plugins:maven-clean-plugin:3.5.0:clean ...
Failed to delete ...\backend\target\classes\com\laundry\audit\internal
```

OneDrive briefly holds files while syncing, so bulk deletion hits transient locks. The
fix uses a **POM property with a portable default** plus a **machine-level override**:

In `backend/pom.xml`:

```xml
<properties>
    <laundry.localBuildDir>${project.basedir}/target</laundry.localBuildDir>
</properties>

<build>
    <directory>${laundry.localBuildDir}</directory>
    ...
</build>
```

In the **user-level** `C:\Users\choua\.m2\settings.xml` (never committed; outside the repo):

```xml
<profiles>
    <profile>
        <id>local-build-dir</id>
        <properties>
            <laundry.localBuildDir>C:/Users/choua/AppData/Local/laundry-platform-build/backend-maven</laundry.localBuildDir>
        </properties>
    </profile>
</profiles>
<activeProfiles>
    <activeProfile>local-build-dir</activeProfile>
</activeProfiles>
```

Maven merges active settings-profile properties over POM properties, so on this machine:

- the build directory is `C:\Users\choua\AppData\Local\laundry-platform-build\backend-maven`;
- `mvn clean` deletes that folder (`Deleting ...\backend-maven`), away from OneDrive;
- the compiled jar ends up at
  `C:\Users\choua\AppData\Local\laundry-platform-build\backend-maven\laundry-backend-0.0.1-SNAPSHOT.jar`;
- generated PlantUML docs go to
  `C:\Users\choua\AppData\Local\laundry-platform-build\backend-maven\spring-modulith-docs\`.

On CI or any normal machine the property is not overridden, so the build directory is the
standard `backend/target/` and nothing about the setup is machine-specific in the repo.
(`ModularityTest` still creates an empty default `backend/target/spring-modulith-docs`
folder as a side effect of `Documenter.Options.defaults()`; it is ignored by git.)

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

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Startup log (abridged, from an actual Maven run):

```
[INFO] --- spring-boot:4.2.1:run (default-cli) @ laundry-backend ---

  .   ____          _            __ _ _
 :: Spring Boot ::                (v4.2.1)

... Starting LaundryApplication using Java 27.0.1.1 ...
... Tomcat initialized with port 8080 (http)
... Tomcat started on port 8080 (http) with context path '/'
... Exposing 2 endpoints beneath base path '/actuator'
... Started LaundryApplication in 4.149 seconds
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
| `writesModuleDocumentation()` | generates PlantUML/C4 diagrams into `spring-modulith-docs/` under the Maven build directory |

`writesModuleDocumentation()` uses `Documenter.Options.defaults().withOutputFolder(...)`.
The folder comes from `System.getProperty("laundry.modulithDocsDir")`, which the Surefire
plugin sets to `${project.build.directory}/spring-modulith-docs` (falling back to
`target/spring-modulith-docs` if run outside Maven). On this machine the files are written
to `C:\Users\choua\AppData\Local\laundry-platform-build\backend-maven\spring-modulith-docs\`.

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

```powershell
> .\mvnw.cmd -B clean test
...
[INFO] --- compiler:3.16.0:compile (default-compile) @ laundry-backend ---
[INFO] Compiling 21 source files with javac [debug parameters release 25] to ...
...
[INFO] --- surefire:3.6.1:test (default-test) @ laundry-backend ---
[INFO] Using auto detected provider org.apache.maven.surefire.junitplatform.JUnitPlatformProvider
[INFO] Running com.laundry.ApplicationSmokeTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- in com.laundry.ApplicationSmokeTest
[INFO] Running com.laundry.ModularityTest
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in com.laundry.ModularityTest
[INFO]
[INFO] Results:
[INFO]
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

Test framework: **JUnit 5** (Jupiter) on the test classpath; Maven's **Surefire** plugin
auto-detects the JUnit Platform provider and runs the tests during the `test` phase.
Results are written to `surefire-reports/` under the Maven build directory
(`com.laundry.ApplicationSmokeTest.txt`, `com.laundry.ModularityTest.txt`, and the matching
`TEST-*.xml` files).

Run one class only:

```powershell
> .\mvnw.cmd -B test "-Dtest=ModularityTest"
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
```

`clean` just forces a fresh build: it deletes the build directory so no compiled class or
stale test result can hide a problem.

> **Harmless warning you will see:** Boot's test starter brings Mockito, which prints
> `Mockito is currently self-attaching to enable the inline-mock-maker` (and a
> `Java agent has been loaded dynamically` JDK warning) on the test JVM. Our tests do not
> use Mockito; the warning does not fail the build. It will be revisited when test tooling
> is configured properly in Step 2.

---

## 8. What was verified at the end of Step 1

| Check | Result |
|---|---|
| `.\mvnw.cmd clean test` | 4 tests passed (`ApplicationSmokeTest` ×1, `ModularityTest` ×3) |
| `.\mvnw.cmd test "-Dtest=ModularityTest"` | 3 tests passed |
| Deliberately forbidden import | build fails with the violation message in section 6.3 |
| `.\mvnw.cmd spring-boot:run` + `curl /actuator/health` | HTTP 200 `{"groups":["liveness","readiness"],"status":"UP"}` |
| `curl /actuator/info` | HTTP 200 |
| `curl /actuator/env` | HTTP 404 (not exposed) |
| `.\mvnw.cmd package` | produces `laundry-backend-0.0.1-SNAPSHOT.jar` (about 27 MB executable fat jar) in the build directory |
| Compiled class version | major 69 = Java 25 bytecode |

---

## 9. What comes next

**Step 2 — [developer workflow](02-developer-workflow.md) (Phase 0, items 2 and 3):**
Maven quality gates (Spotless formatting, Error Prone, `-Werror`, Enforcer), a non-root
runtime `Dockerfile` that packages the tested backend jar, the local Compose stack
(PostgreSQL 18 + PostGIS, SeaweedFS S3, Mailpit), bootstrap scripts and a Jenkins
Declarative Pipeline running the same
`./mvnw -B clean verify` gate, building the image and smoke-testing it. Jenkins replaced
the plan's GitHub Actions default (ADR 013), and SeaweedFS replaced MinIO because official
MinIO images are no longer published (ADR 014).

**Step 3 — [canonical state machines](03-state-machines.md) (Phase 1, item 2):** the
canonical state catalogue and five pure Java state machines (request, quotation, order,
transport leg, inventory revision) with immutable aggregates, JUnit 5 example tests and
jqwik property-based tests over random command sequences. Holds are flags, payment and
processing progress are separate fields, delivery timeout goes to an admin review state
instead of auto-confirming, and a locked revision never changes (ADR 015). The next step,
**Step 4**, brings PostgreSQL 18 + PostGIS in Docker, Flyway migrations, persistence with
Spring and Testcontainers.

---

## 10. Exercises

1. **Run everything.** From `backend/`, run `.\mvnw.cmd clean test`, then
   `.\mvnw.cmd spring-boot:run`, open <http://localhost:8080/actuator/health> in a browser,
   stop with `Ctrl+C`.
2. **Break a boundary on purpose.**
   - Create `backend/src/main/java/com/laundry/custody/CustodyProbe.java`:
     `package com.laundry.custody; public final class CustodyProbe { public static String hi() { return "hi"; } }`
   - Create `backend/src/main/java/com/laundry/provider/internal/Sneaky.java` calling
     `CustodyProbe.hi()`.
   - Run `.\mvnw.cmd test "-Dtest=ModularityTest"`. Read the violation message: which
     module, which file, which allowed targets?
   - Delete both files and confirm the build is green again.
3. **A second boundary rule.** Put a class in `com.laundry.custody.internal` and try to
   use it from `com.laundry.resolution` (which may use custody's public root, but not its
   internals). What does the violation say about "non-exposed" types?
4. **Change the port from the environment.** In PowerShell:
   `$env:SERVER_PORT=9090; .\mvnw.cmd spring-boot:run`, then call
   `http://localhost:9090/actuator/health`. Remove the variable afterwards
   (`Remove-Item Env:SERVER_PORT`).
5. **Inspect what Maven resolved.**
   - `.\mvnw.cmd dependency:tree` — find the Spring Boot, Spring Modulith and JUnit versions.
   - `.\mvnw.cmd help:effective-pom` — search for `maven-compiler-plugin` and confirm
     `release` 25 and `-Xlint:all` came from our POM.
6. **Read the docs** (official, free):
   - Spring Boot reference — <https://docs.spring.io/spring-boot/>
   - Spring Modulith reference — <https://docs.spring.io/spring-modulith/reference/>
   - Apache Maven guides (lifecycle, POM, plugins) — <https://maven.apache.org/guides/>
   - Maven Wrapper — <https://maven.apache.org/wrapper/>

---

## 11. Glossary

| Term | Meaning |
|---|---|
| **JDK / JVM** | Java Development Kit (compiler + runtime + tools) / Java Virtual Machine that runs bytecode |
| **`--release 25`** | javac flag that compiles at Java 25 syntax, API and bytecode level regardless of the JDK running it |
| **Maven** | Java build tool that runs lifecycles of phases through plugins |
| **POM** | Project Object Model — `pom.xml`, the project's build definition |
| **Coordinates** | `groupId` + `artifactId` + `version` that identify a Maven artifact |
| **Maven Wrapper** | `mvnw` / `mvnw.cmd` + `.mvn/wrapper/maven-wrapper.properties`: downloads and runs a pinned Maven version |
| **Local repository** | `~/.m2/repository`: cache of downloaded jars and POMs |
| **Parent POM** | A POM we inherit from (`spring-boot-starter-parent`): brings dependency/plugin management and configuration |
| **BOM** | Bill of Materials: a POM listing known-good versions; inherited via parent or imported in `<dependencyManagement>` with `<scope>import</scope>` |
| **`dependencyManagement`** | Declares versions for dependencies without adding them; `<dependencies>` adds them without repeating versions |
| **Dependency scope** | Where a dependency is available: default `compile`, `test`, `runtime`, `provided` |
| **Plugin / goal** | A Maven plugin provides goals (`compiler:compile`, `surefire:test`); goals bind to lifecycle phases or run directly |
| **Lifecycle / phase** | Ordered build steps: `validate → compile → test → package → verify → install → deploy`; running a phase runs earlier phases |
| **Surefire** | Maven plugin that runs JUnit tests in the `test` phase |
| **`spring-boot-maven-plugin`** | Adds `spring-boot:run` and `repackage` (executable fat jar) |
| **Fat jar** | Jar containing our classes, all dependency jars and a Boot launcher: `java -jar` runs the app |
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

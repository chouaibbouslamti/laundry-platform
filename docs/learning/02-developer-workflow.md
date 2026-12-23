# Step 2 - Developer workflow: quality gates, containers and a Jenkins pipeline

> **Plan phase:** Phase 0 - *Foundations* (items 2 and 3: developer workflow and local
> tooling, CI gates).
> **What exists at the end of this step:** automated formatting and static checks inside
> the Maven build, toolchain guards, a non-root container image for the backend jar, a local
> Docker Compose stack (PostgreSQL 18 + PostGIS, SeaweedFS S3, Mailpit), cross-platform
> bootstrap scripts, and a Jenkins Declarative Pipeline that builds, tests, archives and
> smoke-tests the image.
> **What does not exist yet (on purpose):** application code that talks to PostgreSQL,
> object storage or email; security scanners; a container registry; staging deployment.
> Those come with Phase 1 and with the rest of Phase 0 item 3.
> **Decisions recorded:** [ADR 013](../adr/013-jenkins-ci-cd.md) (Jenkins instead of
> GitHub Actions) and [ADR 014](../adr/014-local-object-storage-seaweedfs.md)
> (SeaweedFS instead of MinIO for local S3).

---

## 1. Why this step exists

Step 1 produced a backend that compiles and passes four tests **on one machine, when the
developer remembers to run them**. That is not a delivery process yet. A second developer,
or the same developer six weeks later, could:

- push Java that compiles here but not on JDK 25 because nobody checked the version;
- commit inconsistently formatted code, turning every pull request into a style debate;
- break a module boundary or a health endpoint without noticing until staging;
- build an image on their laptop that behaves differently from the one that reaches a
  server;
- forget which local database port or password the project expects.

Step 2 closes those gaps with a repeatable loop:

1. **A newcomer can set up** the tools and local dependencies with one script.
2. **The build refuses bad code** (formatting, compiler warnings, toolchain version)
   before tests even run.
3. **The application ships as a container image** built the same way everywhere.
4. **A CI server runs the same checks** on every push and records what happened, so
   "green" no longer depends on someone's laptop.

The plan lists this as Phase 0 item 2 (developer workflow and CI) and part of item 3
(local tooling). Everything here is deliberately local-only infrastructure; hosting a
shared Jenkins, registries and staging is the next slice of Phase 0.

---

## 2. The big picture

```
  developer workstation                         GitHub                    Jenkins (local container)
  ---------------------                         ------                    --------------------------
  edit Java / docs
        |
        |  ./backend/mvnw spotless:apply
        |  ./backend/mvnw clean verify  <-- same gates as CI, fast feedback
        |
        |  git commit && git push ------------------->  main branch
                                                          |
                                                          | (manual build / polling now,
                                                          |  webhook once Jenkins has a public URL)
                                                          v
                                                    Jenkins Pipeline job "laundry-platform"
                                                    reads Jenkinsfile from the repo
                                                          |
                                    +---------------------+----------------------+
                                    |                                            |
                              Maven + JDK 25                                Docker daemon
                              (inside Jenkins container)                    (host socket)
                                    |                                            |
                      validate -> compile -> test -> package           build image -> run container
                      Spotless, Enforcer, Error Prone,                 -> check /actuator/health via bash
                      JUnit tests, executable jar                      -> remove test container
                                    |                                            |
                              archived jar + JUnit test report in Jenkins build page
```

Local dependencies (PostgreSQL, SeaweedFS, Mailpit) run beside all this in `infra/`, but
the application is not wired to them yet.

---

## 3. CI/CD in plain language

- **Continuous Integration (CI)** means every change is merged into a shared main line
  only after an automated build and test run has checked it. Humans still review code;
  CI checks that the code actually builds and behaves.
- **Continuous Delivery** means every change that passes CI produces a deployable
  artifact (here, a jar and a Docker image) that *could* be released at any time.
- **Continuous Deployment** goes one step further and releases automatically. This
  project is not there yet: deploying to a real host needs a staging host, credentials
  and a release decision.

A **pipeline** is the ordered set of automated stages. In this repository it is written in
a file called [`Jenkinsfile`](../../Jenkinsfile) at the repository root, using **Declarative
Pipeline** syntax. That file is the single source of truth for CI: review it like code,
and a change to the process goes through the same pull request as a change to the app.

Why **Jenkins** and not GitHub Actions, which the plan's directory sketch implied? The
project owner asked to use Jenkins explicitly as part of learning CI/CD operations. This
is recorded in [ADR 013](../adr/013-jenkins-ci-cd.md). It is a real trade-off: Jenkins has
to be hosted and secured by us, but it teaches the controller/agent/plugin model that
many companies still run.

Jenkins vocabulary used in this step:

| Term | Meaning here |
|---|---|
| **Controller** | The Jenkins server that stores jobs, schedules builds and serves the web UI on <http://localhost:8081>. |
| **Agent / node** | A machine that actually executes a build. Locally, the controller also acts as the agent (`agent any`). In a real setup, dedicated agents run builds so the controller stays responsive. |
| **Executor** | A build slot on a node. The local image has two. |
| **Job / project** | The configured task `laundry-platform`. It does not contain build steps itself; it points at the repository and `Jenkinsfile`. |
| **Build** | One run of the pipeline, numbered 1, 2, 3... |
| **Workspace** | The checkout directory Jenkins gives each build (`/var/jenkins_home/workspace/laundry-platform` in the container). |
| **Stage** | A named block in the Jenkinsfile shown separately in the UI (Checkout, Format, Build and test, ...). |
| **Step** | One command inside a stage, for example `sh './mvnw -B ...'`. |
| **Plugin** | An extension installed into Jenkins (Git, Pipeline, JUnit, Timestamper, ...). |
| **Artifact** | A file Jenkins stores from a build so it can be downloaded later (the executable jar). |
| **SCM** | Source Control Management, i.e. Git and the GitHub repository. |

---

## 4. Quality gates inside Maven

All gates are configured in [`backend/pom.xml`](../../backend/pom.xml), pinned to exact
versions so every developer and Jenkins runs the same rules. They run in the standard
Maven lifecycle, which means `./mvnw -B clean verify` locally and in Jenkins exercises
exactly the same checks.

### 4.1 Maven Enforcer - fail early on the wrong toolchain

The `maven-enforcer-plugin` runs in the **`validate`** phase and requires:

- Java **25 or newer** (`[25,)`),
- Maven **3.9.16 or newer** (`[3.9.16,)`).

Why bother when `pom.xml` sets `<release>25</release>`? Because the compiler plugin would
otherwise fail halfway through with a wall of errors when an old JDK tries to compile.
Enforcer turns that into one clear message at the start. On this machine Maven runs on
JDK 27 and compiles at the Java 25 language/API level; the Jenkins container runs JDK 25
directly. Both satisfy `[25,)`.

### 4.2 Spotless - formatting is automatic, not a debate

[Spotless](https://github.com/diffplug/spotless) with **Google Java Format**,
`removeUnusedImports` and `formatAnnotations` is bound to the **`validate`** phase as a
`check`. Consequences:

- `./mvnw validate`, `test`, `package`, `verify` all fail if a Java file is not
  formatted correctly.
- A developer never formats by hand. Run `./mvnw spotless:apply` and the plugin rewrites
  the files; commit the result.
- Code review discusses logic, not whitespace or import ordering.
- Spotless only covers Java in this step. `.editorconfig` exists for editors, and more
  file types (YAML, Markdown, ...) can be added later.

We verified the gate is real, not decorative: a deliberately one-line Java class failed
`validate` with a Spotless diff and `BUILD FAILURE`, then passed once fixed. The
formatting commit that accompanied this step changed all 21 main and 2 test Java files to
Google Java Format; no logic changed.

### 4.3 `javac` warnings and Error Prone - bugs the compiler can catch

The compiler plugin compiles with:

| Argument | What it does |
|---|---|
| `<release>25</release>` | compile against the Java 25 language and standard API, even if Maven runs on JDK 27 |
| `-Xlint:all` | enable all standard javac warnings (unchecked casts, deprecation, serial, ...) |
| `-Werror` | treat any compiler warning as an error |
| `-XDcompilePolicy=simple`, `-XDshould-stop.ifError=FLOW` | required to run a plugin over the compiler's AST before code generation |
| `-Xplugin:ErrorProne` | run [Error Prone](https://errorprone.info/) checks as part of compilation |
| `error_prone_core` 2.54.0 on `annotationProcessorPaths` | the Error Prone plugin jar, pinned |

[Error Prone](https://errorprone.info/) is Google's static analyzer that plugs into
`javac`. It catches bug patterns such as comparing strings with `==`, ignored return
values, wrong format strings or suspicious collection usage. With `-Werror` in place,
every javac **and** Error Prone warning fails the build.

We verified this too: a throwaway class containing `return a == b;` failed `compile` with

```
[WARNING] ... ErrorProneProbe.java:[8,14] [ReferenceEquality] Comparison using reference equality instead of value equality
[ERROR] warnings found and -Werror specified
```

Because Error Prone 2.54 accesses internal `jdk.compiler` APIs, running it on JDK 27
requires extra module exports. These live in
[`backend/.mvn/jvm.config`](../../backend/.mvn/jvm.config), which the Maven Wrapper reads
and passes to the JVM automatically:

```
--add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.main=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.model=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.processing=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED
--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED
--add-opens=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED
--add-opens=jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED
```

The same file makes Error Prone work on the JDK 25 Jenkins container. It is a compatibility
shim for the analyzer, not an application runtime flag; it is only used by Maven.

### 4.4 What `clean verify` runs

| Phase | Plugins that act | Result |
|---|---|---|
| `validate` | Enforcer, Spotless check | wrong JDK/Maven or unformatted Java stops here |
| `compile` | compiler plugin + Error Prone, `-Werror` | main classes, warnings are errors |
| `test-compile` | same compiler config for tests | test classes |
| `test` | Surefire | `ModularityTest` and `ApplicationSmokeTest` run |
| `package` | Spring Boot plugin | `target/laundry-backend-0.0.1-SNAPSHOT.jar` (executable fat jar) |
| `verify` | (no extra plugin yet) | final success marker after package + integration-test phase |

Typical local run on this machine is about 10-15 seconds warm; Jenkins runs the same
lifecycle on Linux.

---

## 5. Containers: packaging the backend as a Docker image

### 5.1 Image and container

A **Docker image** is an immutable, layered filesystem plus metadata (start command, user,
ports). A **container** is a running instance of an image. We build the image once from
the same `Dockerfile` everywhere (developer machine, Jenkins, later a server), so the
runtime environment (JDK, OS user, file paths) does not depend on the host.

### 5.2 The Dockerfile: tested jar first, runtime image second

[`backend/Dockerfile`](../../backend/Dockerfile) is deliberately a **single runtime
stage**. Maven (locally or in Jenkins) builds, checks and tests the application and leaves
an executable fat jar. Docker then only packages that jar:

1. `FROM eclipse-temurin:25-jdk` - the runtime JVM image.
2. Create a system user `laundry` (UID 999 in this image) and switch to it with
   `USER laundry`.
3. `COPY --chown=laundry:laundry target/laundry-backend-*.jar /app/app.jar` - the only
   application file that enters the image.
4. `EXPOSE 8080`, `ENTRYPOINT ["java", "-jar", "/app/app.jar"]`.

Why package the jar instead of compiling inside the Dockerfile? A Dockerfile could have a
second `FROM ... AS build` stage that runs Maven (a multi-stage build). We tried that
first, and it has two costs here:

- **Duplicate work.** Maven would resolve the same dependencies and compile the same code a
  second time, inside a fresh container whose Maven cache is not the developer's or
  Jenkins' cache. On a slow connection the image stage spent more time downloading jars
  than building anything (see section 8.4).
- **Two ways to build.** The tested jar from the `clean verify` stage is already the exact
  artifact we want to run; rebuilding from source inside Docker opens the door to
  differences between "the thing CI tested" and "the thing in the image".

Why not root? If the application is ever compromised, the process runs as `laundry` and
cannot write to system files. Why avoid compiling, formatting or testing again in the
image? Those gates belong to Maven (`clean verify`) and already ran before the image stage;
the image stage should not be able to silently accept source that skipped them.

**Base image note (honest trade-off).** For a production image
`eclipse-temurin:25-jre` is the better base: same JVM, no compiler, roughly 100 MB smaller.
The Dockerfile currently uses `eclipse-temurin:25-jdk` because that image is already
available in this local/offline environment and the registry was too slow to pull another
large base image. Switching back to `eclipse-temurin:25-jre` is a one-line change in
`FROM` once normal registry access is available; nothing else in the build depends on the
JDK tools being present at runtime.

[`backend/.dockerignore`](../../backend/.dockerignore) keeps the build context small:

```
target/*
!target/laundry-backend-*.jar
```

Only the executable jar from `target/` is sent to the Docker daemon; class files, test
reports and `target/*.jar.original` stay out.

### 5.3 Building and testing the image by hand

Maven must build the jar before `docker build`:

```powershell
cd backend
.\mvnw.cmd -B clean verify
cd ..
docker build -t laundry-backend:local -f backend/Dockerfile backend
docker run --rm -p 127.0.0.1:18080:8080 laundry-backend:local
# in another terminal:
curl.exe http://localhost:18080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

> **On this machine:** the OneDrive Maven override (see README) writes the jar to
> `C:\Users\choua\AppData\Local\laundry-platform-build\backend-maven` instead of
> `backend\target`. Copy the jar into `backend\target` before running `docker build`
> locally; Jenkins has no such override and builds straight into `backend\target`. The
> build stage in `Jenkinsfile` relies on that path.

We verified the image as built in this step: configured user `laundry`, UID 999 inside the
container, `/actuator/health` returning `UP`, and image size `639369627` bytes (about
610 MiB, dominated by the Temurin JDK base). The local Docker build took about 21 seconds
using the cached base image; Jenkins build #4 used the same Dockerfile and produced a
`639369710`-byte image.

---

## 6. Local dependencies with Docker Compose

[`infra/compose.yaml`](../../infra/compose.yaml) starts three services on a private Compose
network. Every host port is published on **`127.0.0.1` only**, and values are read from
`.env` (copied from `.env.example`).

| Service | Image | Host -> container port | Purpose | Health check |
|---|---|---|---|---|
| `postgres` | `postgis/postgis:18-3.7` | `5433 -> 5432` | PostgreSQL 18 + PostGIS, used from Step 4 | `pg_isready` |
| `object-storage` | `chrislusf/seaweedfs:4.59` | `9000 -> 8333` | S3-compatible API for evidence files | HTTP `:9333/cluster/status` |
| `mailpit` | `axllent/mailpit:v1.35.1` | `1025 -> 1025` SMTP, `8025 -> 8025` UI | catches all outgoing mail locally | HTTP `:8025/livez` |

**Why PostgreSQL is on 5433.** This machine already has a native PostgreSQL listening on
5432. Mapping the container to 5433 avoids a clash without changing the native install.
The application reads the port from environment variables when it is wired in Phase 1, so
another developer can choose 5432 or 5433 in their own `.env`.

**Why SeaweedFS and not MinIO.** The architecture plan chose MinIO for local
S3-compatible object storage. In October 2025 MinIO moved to a source-only distribution and
stopped publishing official container images (Docker Hub and Quay); the Docker Hub
repository no longer resolves. Pulling unofficial third-party repackages for a store that
will hold customers' evidence photos is a supply-chain risk. SeaweedFS is actively
maintained and publishes a pinned image, and its S3 gateway speaks the same protocol. The
architecture does not change: the backend talks S3 through configuration
(`S3_ENDPOINT`, `S3_BUCKET`, keys) and later a `FileStore` port, so production can use any
S3-compatible service. See [ADR 014](../adr/014-local-object-storage-seaweedfs.md).

Verified locally:

- all three containers reached `healthy`;
- PostgreSQL answered `PostgreSQL 18.7 ...` with PostGIS installed;
- SeaweedFS answered an S3 `ListAllBuckets` request on <http://localhost:9000> with
  HTTP 200 and created a bucket with a plain `PUT /laundry-evidence`, HTTP 200;
- Mailpit's UI answered HTTP 200 on <http://localhost:8025>.

Two honest caveats:

- **Nothing in the backend uses these services yet.** The database arrives with Flyway in
  Step 4, uploads and email much later. They exist now so the environment is ready and the
  team agrees on ports and credentials.
- **The local SeaweedFS has no authentication configured.** It is bound to `127.0.0.1` and
  there is no application upload code yet. An identity/access-key configuration is part of
  wiring uploads in Phase 1/2. Do not publish port 9000 on a shared network.

Useful commands:

```powershell
docker compose -f infra/compose.yaml up -d
docker compose -f infra/compose.yaml ps
docker compose -f infra/compose.yaml logs -f object-storage
docker compose -f infra/compose.yaml down        # add -v to also delete data volumes
```

---

## 7. Bootstrap scripts

The plan calls the setup entry point `make bootstrap`. `make` is not installed by default
on Windows, so the repository provides two scripts with the same behaviour:

- [`scripts/bootstrap.ps1`](../../scripts/bootstrap.ps1) for Windows PowerShell,
- [`scripts/bootstrap.sh`](../../scripts/bootstrap.sh) for macOS/Linux (POSIX `sh`).

They check JDK >= 25, Git, Docker engine and Compose plugin, the Maven Wrapper (which
reports Maven 3.9.16), and Node.js (a warning only until the web apps arrive in Phase 2).
If `.env` is missing they copy `.env.example` to `.env`; they never overwrite an existing
`.env` and never commit it. With `-StartInfra` / `--start-infra` they also start the local
Compose stack and wait for it.

One practical PowerShell lesson from writing this: Windows PowerShell 5.1 treats output on
stderr as a terminating error when `$ErrorActionPreference = 'Stop'` is set, and tools
like `java -version` write their version banner to stderr while succeeding. The script
switches to `Continue` temporarily and captures native command output explicitly; the first
version failed for exactly that reason. The Jenkins Linux agent does not have this
problem.

Run it from the repository root:

```powershell
.\scripts\bootstrap.ps1 -StartInfra
```

```sh
./scripts/bootstrap.sh --start-infra
```

---

## 8. Jenkins in practice

### 8.1 The local Jenkins container

[`infra/jenkins/Dockerfile`](../../infra/jenkins/Dockerfile) builds `laundry-jenkins:local`
from `jenkins/jenkins:lts-jdk25` (controller version 2.580.3) and adds:

- `git`, `curl`, `unzip` and certificates - needed to clone the repository and let the
  Maven Wrapper unpack Maven;
- static Docker CLI 29.9.3 - so pipeline steps can call `docker build`/`docker run`;
- the Docker **buildx** plugin 0.39.1, copied from Docker's official binary image
  `docker/buildx-bin@sha256:65035f...` (pinned by digest) - makes `DOCKER_BUILDKIT=1`
  work so `docker build` uses BuildKit instead of the old builder;
- a pinned plugin set from [`plugins.txt`](../../infra/jenkins/plugins.txt):
  `workflow-aggregator` (Pipeline), `git`, `junit` (test reports), `timestamper`
  (timestamps in console) and `ws-cleanup` (`cleanWs`).

[`infra/jenkins/compose.yaml`](../../infra/jenkins/compose.yaml) starts it with:

- web UI mapped to <http://localhost:8081> (8080 is used by the app);
- a named volume `jenkins-home` at `/var/jenkins_home` (jobs, build history, plugins, and
  the Maven cache configured in the Jenkinsfile live there);
- the host Docker socket `/var/run/docker.sock` mounted in - this is how `docker build`
  inside the pipeline creates images on the host Docker engine;
- setup wizard disabled and security disabled.

> **Security warning.** This local Jenkins is a learning/demo setup: anyone who can reach
> port 8081 is an administrator, it runs as `root` so the mounted Docker socket works, and
> it controls the host Docker daemon. Keep it bound to localhost and never use this
> compose file on a shared or internet-facing host. A real Jenkins needs authentication,
> authorization, HTTPS, credentials stored in Jenkins' credential store, and dedicated
> build agents rather than root + socket on the controller.

Start it:

```powershell
docker compose -f infra/jenkins/compose.yaml up -d --build
docker compose -f infra/jenkins/compose.yaml logs -f jenkins
```

For the build steps, Jenkinsfile sets:

- `MAVEN_OPTS` with `-Dstyle.color=never` (clean console logs) and
  `-Dmaven.repo.local=${JENKINS_HOME}/.m2/repository`;
- `MAVEN_USER_HOME=${JENKINS_HOME}/.m2` so Maven Wrapper distributions and downloaded
  jars persist in the Jenkins volume across builds;
- `DOCKER_BUILDKIT=1` so the container image stage uses BuildKit through the buildx
  plugin in the local Jenkins image.

A cold build downloads dependencies through the container network; later builds reuse
the cache in the volume. In this environment the first download was slow (tens of kB/s),
which is why the build cache location matters so much; on a normal connection a cold
build is a couple of minutes.

### 8.2 Creating the job

A job is not stored in this repository (it points at the repository). For a fresh Jenkins
volume, create it once - in the UI:

1. **New Item** -> name `laundry-platform` -> **Pipeline** -> OK.
2. **Pipeline** section: Definition **Pipeline script from SCM**.
3. SCM **Git**, Repository URL `https://github.com/chouaibbouslamti/laundry-platform.git`.
4. Branch Specifier `*/main`.
5. Script Path `Jenkinsfile`.
6. Save, then **Build Now**.

Or with the REST API using [`infra/jenkins/job.xml`](../../infra/jenkins/job.xml) as the
job definition (Jenkins still issues a CSRF crumb even with security disabled, and the
crumb must come from the same curl cookie jar/session):

```powershell
$jar = "$env:TEMP\laundry-jenkins-cookies.txt"
$crumb = curl.exe -s -c $jar http://localhost:8081/crumbIssuer/api/json | ConvertFrom-Json
$h = "$($crumb.crumbRequestField): $($crumb.crumb)"
curl.exe -s -b $jar -H $h -H "Content-Type: application/xml" `
  --data-binary "@infra/jenkins/job.xml" `
  "http://localhost:8081/createItem?name=laundry-platform"
# then trigger a build:
curl.exe -s -b $jar -H $h -X POST "http://localhost:8081/job/laundry-platform/build"
```

The job definition is also in the repository so the local setup is reproducible; a job
stored in the Jenkins UI/volume is configuration, not application code, and contains no
secrets (the GitHub URL is public; the local instance has no credentials).

There is no webhook configured on GitHub for this local instance. GitHub cannot reach
`http://localhost:8081`, and no public tunnel or shared Jenkins host exists yet. Locally
we trigger builds through the UI/API. In a real team setup:

- enable **GitHub hook trigger for GITScm polling** and/or **Poll SCM** if webhooks are
  not possible;
- add a repository webhook pointing at `https://<jenkins-host>/github-webhook/` (the
  `git` plugin is already installed; the GitHub Branch Source plugin can be added later
  if a Multibranch Pipeline is preferred);
- protect `main` in GitHub and mark the Jenkins job as a required status check.

Those are repository/host administration steps for Phase 0 item 3, not faked here.

### 8.3 The stages of `Jenkinsfile`

Read that file next to this table. Every build runs:

| Stage | Command(s) | What Jenkins does | Why it matters |
|---|---|---|---|
| **Checkout** | `cleanWs()`, `checkout scm` | wipes the workspace and checks out the exact commit built | no leftovers from a previous build or manual edits |
| **Toolchain** | `java -version`, `./backend/mvnw -B --version` | prints JDK and Maven versions from the agent | makes the "did CI use the right tool?" question visible in the log |
| **Format** | `cd backend && ./mvnw -B spotless:check` | fails fast on any unformatted Java | gives a short, clear stage name for the most common failure |
| **Build and test** | `cd backend && ./mvnw -B clean verify` | Enforcer, Spotless (again in `validate`), compile with Error Prone + `-Werror`, JUnit tests, executable jar | the complete quality gate |
| **Archive artifact** | `archiveArtifacts 'backend/target/laundry-backend-*.jar'`, fingerprint | stores the jar on the build page | the exact tested binary can be downloaded later and traced by fingerprint |
| **Container image** | `docker build -t laundry-backend:build-${BUILD_NUMBER} -f backend/Dockerfile backend`, `docker image inspect` | builds the runtime image from the jar produced in the previous stage | tests the Dockerfile every build, not only when someone remembers |
| **Image smoke test** | `docker run -d` the built image, poll `/actuator/health` from inside it with `docker exec ... bash /dev/tcp`, always remove the container | proves the image actually boots and serves traffic from the built jar | catches missing entrypoints, bad users, wrong jar path or broken config that `docker build` alone misses |

Notes on the pipeline:

- **Order matters: test, then package.** The image stage runs after **Build and test** and
  **Archive artifact**, so the jar it copies is exactly the jar that passed the gates and
  was archived. Maven is never invoked inside Docker.
- **`clean verify` also runs Spotless.** The separate **Format** stage is intentional for
  readability and fast failure; the second run inside `verify` is cheap because Spotless
  caches its result and guarantees that someone running only Maven gets the same gate.
- **The smoke test needs no extra image.** The runtime image is Ubuntu-based and contains
  `bash`, whose `/dev/tcp` pseudo-device opens a TCP socket. `docker exec ... bash -c`
  sends `GET /actuator/health HTTP/1.0` to `127.0.0.1:8080`, reads the response, and the
  pipeline retries every two seconds (up to 60 seconds) until `"status":"UP"` appears.
  Because the check runs inside the application container, no host port is published and
  no `curl` image has to be pulled. The `trap` removes the app container even when the
  smoke test fails, so a failed build does not leak a running container.
- **Timeout and history.** The pipeline has a 30-minute timeout, no concurrent builds of
  the same job, timestamps on every log line, and keeps only the last 20 builds.
- **Post actions** run even after failure: `junit` publishes
  `backend/target/surefire-reports/TEST-*.xml` to the Test Result page, and success/failure
  blocks print a short message with the local reproduction command.

### 8.4 What we actually observed (including real failures)

This pipeline was developed by running it for real on 2026-12-23 against the pushed
GitHub `main` branch in the local Jenkins container. The network to Maven Central,
Docker Hub and plugin mirrors was very slow in this environment (tens of kB/s), which
turned the exercise into a useful lesson in cache placement and fail-fast behavior:

- **Build #1 - FAILURE.** Checkout and Toolchain passed. The Format stage failed while
  Maven downloaded `guava:33.6.0-jre` from Maven Central with
  `Premature end of Content-Length delimited message body`. The pipeline **failed closed**
  and showed exactly which stage failed. It also revealed that Maven's cache was in
  `/root/.m2`, outside the Jenkins volume, so a recreated container would lose it.
- **Fix before build #2:** Jenkinsfile points `MAVEN_USER_HOME` and `maven.repo.local`
  at `${JENKINS_HOME}/.m2`, inside the persistent `jenkins-home` volume. The warm cache
  made the next Maven run take about 40 seconds instead of many minutes.
- **Build #2 - ABORTED by the 30-minute timeout.** Checkout, Toolchain, Format, Build and
  test (4 tests passed, jar built) and Archive all succeeded. The Container image stage
  used the legacy Docker builder (the Jenkins image had no buildx plugin), which ignored
  the existing build cache and started downloading all Maven dependencies again inside a
  fresh Docker build container. At 30 minutes Jenkins reported
  `Timeout has been exceeded` and aborted the build.
- **Intermediate attempt (#3) - cancelled by hand after diagnosis.** With the buildx
  plugin installed and `DOCKER_BUILDKIT=1` set, BuildKit worked, but the Jenkins BuildKit
  builder still tried to run the Dockerfile's `dependency:go-offline` step from scratch in
  a fresh build container; its cache is separate from the Maven cache. Protocol logs showed
  the image stage starting over instead of packaging the tested jar. That confirmed the
  Dockerfile design itself was the problem: it duplicated Maven's job inside Docker.
- **Final design:** `backend/Dockerfile` packages the already-tested Maven jar into a
  non-root runtime image (section 5.2). The Jenkins image gets buildx from Docker's
  official `docker/buildx-bin` binary image. The smoke test uses `bash` inside the app
  container instead of pulling a helper image.
- **Build #4 - SUCCESS**, total duration **156,872 ms (about 2 min 37 s)**:
  - Toolchain reported OpenJDK **25.0.5.1** (Temurin) and Maven **3.9.16** via the wrapper;
  - Format stage: Spotless passed;
  - Build and test: **4 tests, 0 failures, 0 errors, 0 skipped**
    (`ApplicationSmokeTest` 1, `ModularityTest` 3), executable jar built;
  - Artifact: `backend/target/laundry-backend-0.0.1-SNAPSHOT.jar` archived and
    fingerprinted;
  - Container image: `laundry-backend:build-4`, size **639,369,710 bytes** (about 610 MiB);
  - Image smoke test: polling started at 19:50:35 UTC and passed at 19:50:54 UTC with
    `{"groups":["liveness","readiness"],"status":"UP"}`; the temporary container was
    removed afterwards;
  - Post actions: JUnit publisher recorded **4 tests, 0 failures**; final message
    `Pipeline passed: jar archived, image laundry-backend:build-4 built and smoke-tested.`

The failure history is not hidden: builds #1-#3 remain on the Jenkins job page as evidence
that stages fail visibly, and they are why the final pipeline has a persistent Maven
cache, a jar-first image, and a smoke test with no extra image dependency.

### 8.5 What is deliberately not in the pipeline yet

The plan's eventual gates are: format/lint, type check, unit/module/integration tests,
contract diff, build images, **scans**, **deploy**, smoke test. Step 2 implements the
parts that can be genuinely verified today. Not yet implemented, and not pretended:

- **Security scans** (Trivy image scan, gitleaks secret scan, dependency/licence checks):
  add them as stages with real scanner images and a defined failure policy.
- **Registry push and staging deploy:** no registry or staging host exists yet. Once
  they do, the image stage tags with the commit SHA and pushes, and a deploy stage
  promotes the *same* image (never rebuilds on the server) to staging.
- **Branch protection in GitHub:** requires a Jenkins URL GitHub can reach and a status
  context; document and enable in Phase 0 item 3 with admin credentials.
- **Webhook triggering:** see 8.2.

The architecture plan's deploy target (Phase 5 / later) stays: one host running Caddy, the
API and web apps as containers, with PostgreSQL managed or on a second private host.

---

## 9. What was verified at the end of Step 2

| Check | Result |
|---|---|
| `.\scripts\bootstrap.ps1 -StartInfra` | all required tools OK (JDK 27, Git 2.53.0, Docker 29.10.2, Compose 5.8.1, Maven Wrapper 3.9.16, Node 26.15.1), `.env` created from `.env.example`, infra started |
| `sh scripts/bootstrap.sh` (Git Bash) | same checks OK; `.env` left untouched; `sh -n` syntax check passes |
| `docker compose -f infra/compose.yaml ps` | `postgres`, `object-storage`, `mailpit` all running and `healthy` |
| PostgreSQL | `PostgreSQL 18.7` (PostGIS image `postgis/postgis:18-3.7`), reachable on `127.0.0.1:5433` |
| SeaweedFS S3 | `GET /` HTTP 200 (empty `ListAllBuckets`), `PUT /laundry-evidence` HTTP 200 on `127.0.0.1:9000` |
| Mailpit | UI HTTP 200 at <http://localhost:8025> |
| Formatting gate probe | deliberately unformatted class failed `.\mvnw.cmd -B validate` with a Spotless diff; deleted afterwards |
| Error Prone probe | class with `a == b` failed `.\mvnw.cmd -B compile` with `[ReferenceEquality]` and `warnings found and -Werror specified`; deleted afterwards |
| `.\mvnw.cmd -B clean verify` | 23 Java files clean, 4 tests passed, executable jar built (about 26 MB) |
| Local Docker build | `laundry-backend:local` built in about 21 s; `639,369,627` bytes; configured user `laundry`, runtime uid 999; `/actuator/health` returns `UP` |
| Local Jenkins image | `laundry-jenkins:local` from `jenkins/jenkins:lts-jdk25` (Jenkins 2.580.3, JDK 25), buildx 0.39.1, Docker CLI 29.9.3, 71 plugin files installed; UI on <http://localhost:8081> |
| Jenkins job | `laundry-platform` (Pipeline script from SCM, branch `*/main`, path `Jenkinsfile`) |
| Jenkins build #4 | **SUCCESS** in 156,872 ms: all stages passed, 4 tests / 0 failures published, jar archived and fingerprinted, image `laundry-backend:build-4` (639,369,710 bytes) built and smoke-tested with `status: UP`, no leftover container |
| `docker compose config` | `infra/compose.yaml` parses with no warnings |

Not yet verified/done because the prerequisites do not exist on this machine: GitHub
webhook triggering, branch protection on GitHub, security scans, registry push and
staging deployment (all tracked for Phase 0 item 3, not simulated).

---

## 10. Exercises

1. **Break formatting on purpose.** Add a badly formatted class under
   `backend/src/main/java/com/laundry/`, run `.\mvnw.cmd -B validate` and read the diff;
   run `.\mvnw.cmd spotless:apply` and re-run. Delete the class when done.
2. **Break a bug pattern.** Add a class comparing two `String` parameters with `==`, run
   `.\mvnw.cmd -B compile`, and find `[ReferenceEquality]` in the output.
3. **Explore a Jenkins build.** Open <http://localhost:8081>, click `laundry-platform`,
   build #4 (or the latest green build). Look at Stage View, Console Output, **Tests**
   (the four Surefire tests) and **Artifacts** (the jar). Compare it with failed builds
   #1 and #2 to see how failures show up.
4. **Watch a failure stay contained.** Push a commit that violates formatting (or edit
   the job to a bad branch), trigger a build, and notice that stages after the failure are
   skipped while `post { always }` still publishes test results if any exist.
5. **Restart Jenkins.** Run `docker compose -f infra/jenkins/compose.yaml restart`, wait
   for the UI, and confirm build history and the Maven cache survived in the volume.
6. **Try the bootstrap script.** Delete `.env` (it is local only), run
   `.\scripts\bootstrap.ps1`, and confirm it is recreated from `.env.example`; then start
   infra with `-StartInfra`.

---

## 11. Cheat sheet

From the repository root:

| Command | What it does |
|---|---|
| `.\scripts\bootstrap.ps1` | check local tools, create `.env` if missing |
| `.\scripts\bootstrap.ps1 -StartInfra` | same + start PostgreSQL/SeaweedFS/Mailpit |
| `docker compose -f infra/compose.yaml ps` | health/status of local dependencies |
| `docker compose -f infra/compose.yaml down` | stop local dependencies |
| `docker compose -f infra/jenkins/compose.yaml up -d --build` | start local Jenkins on <http://localhost:8081> |
| `docker compose -f infra/jenkins/compose.yaml logs -f jenkins` | follow Jenkins controller logs |
| `docker build -t laundry-backend:local -f backend/Dockerfile backend` | build the backend image by hand (requires the jar in `backend/target`; run `clean verify` first) |
| `docker run --rm -p 127.0.0.1:18080:8080 laundry-backend:local` | run the image on port 18080 |

From `backend/`:

| Command | What it does |
|---|---|
| `.\mvnw.cmd spotless:apply` | auto-format Java |
| `.\mvnw.cmd -B validate` | Enforcer + Spotless check only (fast) |
| `.\mvnw.cmd -B compile` | compile with Error Prone and `-Werror` |
| `.\mvnw.cmd -B clean verify` | full local equivalent of the CI gate |
| `.\mvnw.cmd -B spring-boot:run` | run the app on port 8080 |

In Jenkins:

- `http://localhost:8081/job/laundry-platform/` - job page
- `http://localhost:8081/job/laundry-platform/lastBuild/console` - console output
- `http://localhost:8081/job/laundry-platform/lastBuild/testReport/` - JUnit results
- `http://localhost:8081/api/json` - basic status API (no auth in local demo)

---

## 12. Glossary

| Term | Meaning |
|---|---|
| **CI / CD** | Continuous Integration (automated build + tests on every change) / Continuous Delivery (always releasable) or Deployment (released automatically). |
| **Pipeline as code** | The build definition lives in the repository (`Jenkinsfile`) and is reviewed like code. |
| **Stage / step** | Named phase of a pipeline / individual command inside it. |
| **Controller / agent / executor** | Jenkins server that schedules work / machine that runs it / concurrent build slot. |
| **Workspace** | Per-job working directory on the agent. |
| **Artifact / fingerprint** | File kept after a build / hash-based record that pinpoints which build produced it. |
| **Webhook / polling** | GitHub pushing an event to Jenkins / Jenkins checking GitHub on a timer. |
| **Spotless** | Maven plugin that enforces/auto-applies code formatting. |
| **Error Prone** | Static analyzer running inside `javac` that flags common Java bug patterns. |
| **Maven Enforcer** | Maven plugin that fails a build when environment rules (JDK, Maven version) are not met. |
| **S3** | The de-facto object storage HTTP API (buckets + keys), implemented by AWS S3, SeaweedFS and others. |
| **Runtime image** | A Docker image containing only what is needed to run the already-built jar (JVM, non-root user), not the Maven build tools. |
| **Compose** | Docker tool that starts a group of containers described in `compose.yaml`. |
| **Health check / smoke test** | Automated proof that a service is alive / a quick end-to-end check that a built artifact actually works. |
| **Fail fast** | Stop at the earliest clear failure instead of continuing and producing a misleading result. |

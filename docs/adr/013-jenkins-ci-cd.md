# ADR 013 — Jenkins for CI/CD

- **Status:** Accepted
- **Date:** 2026-12-23
- **Plan reference:** Section 5 (CI/CD gates, tooling, local experience) and Phase 0 item 2

## Context

The architecture plan asks for CI gates in this order: format and lint, type check,
unit/module/integration tests, contract diff, build images, scans, deploy, smoke test. Its
repository blueprint shows `.github/` workflows, which would normally mean GitHub Actions.

After Step 1 the project owner asked to run CI/CD through **Jenkins** instead, and to use
the setup as a learning opportunity. The source repository still lives on GitHub, so
Jenkins needs a way to read it (webhook or polling) and a JDK 25 agent with Docker for the
image stage.

## Decision

- Keep the pipeline **as code** in a root-level `Jenkinsfile` using Declarative Pipeline
  syntax. The same file works in a Multibranch Pipeline or a Pipeline job configured with
  "Pipeline script from SCM".
- Use a controller/agent model: a Jenkins controller schedules builds; agents provide
  JDK 25+, Git, Docker and the workspace. For local learning,
  `infra/jenkins/compose.yaml` starts a single-container controller that also runs builds.
- Pipeline stages for this step:
  1. **Checkout** — clean workspace and checkout the exact commit.
  2. **Toolchain** — print the agent's Java and Maven Wrapper versions.
  3. **Format** — `./mvnw -B spotless:check`.
  4. **Build and test** — `./mvnw -B clean verify`: Enforcer, Spotless, compile with
     `--release 25`, `-Xlint:all -Werror` and Error Prone, then Surefire tests and the
     executable jar.
  5. **Archive artifact** — keep and fingerprint the jar in the Jenkins build.
  6. **Container image** — `docker build` the runtime `backend/Dockerfile` from the jar
     produced and tested in the previous stages.
  7. **Image smoke test** — run the built image and check `/actuator/health` for
     `status: UP` from inside the container with `bash`'s `/dev/tcp` (no helper image
     pull).
  8. **Post actions** — publish Surefire XML in Jenkins' test report and show a success or
     failure message.
- GitHub is still the source of truth. Jenkins jobs point at the GitHub repository; a
  GitHub webhook makes builds start immediately once Jenkins has a reachable URL (polling
  SCM or manual "Build Now" works locally).
- Branch protection on GitHub should require the Jenkins build status check on `main`.
  This is a repository administration setting; it is documented in the learning guide and
  enabled once a shared Jenkins instance is reachable from GitHub.
- Scans (Trivy, gitleaks, licence checks), registry push and staging deployment are **not**
  faked now. They join the pipeline in Phase 0 item 3 / later steps when the staging host,
  registry and scanner credentials exist.
- The local Jenkins container in `infra/jenkins/` is for development only: security is
  disabled and the controller receives the host Docker socket. A shared/production Jenkins
  uses security, HTTPS and dedicated agents.

## Consequences

- The build definition is reviewed and versioned with the code; there is no clicking
  together of jobs in the UI.
- Local runs and Jenkins runs execute the same Maven lifecycle, so a green
  `./mvnw -B clean verify` and a green Jenkins build mean the same checks passed.
- Jenkins itself becomes infrastructure the team must host, patch, back up and secure.
- GitHub Actions would have been less to host for a three-person team, but Jenkins is the
  explicit project-owner choice.
- Whether a job uses a webhook or polling is visible in build causes; locally, polling or
  manual builds are the practical options.

## Rejected options

- **GitHub Actions:** the plan's default, but the project owner chose Jenkins.
- **Freestyle Jenkins jobs configured in the UI:** not versioned, hard to review, easy to
  drift from the repository. `Jenkinsfile` is the only supported description.
- **Running production builds directly on the controller with root and Docker socket:**
  acceptable only for the local learning container; not safe for shared use.
- **Building the image with a hand-written `docker build` in a shell script only:**
  bypasses Jenkins stage visibility and artifact/report publishing.
- **Compiling the backend again inside a multi-stage Dockerfile:** duplicates Maven's
  dependency resolution and compilation in a fresh container cache, and makes the image
  from source that CI did not necessarily test. The tested jar is packaged directly.

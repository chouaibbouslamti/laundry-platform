#!/usr/bin/env sh
# Check local prerequisites for the Laundry Platform backend.
# Usage: scripts/bootstrap.sh [--start-infra]
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$ROOT"

START_INFRA=0
if [ "${1:-}" = "--start-infra" ]; then
    START_INFRA=1
fi

failed=""
missing_optional=""

# check NAME OK DETAIL REQUIRED(1/0)
check() {
    name=$1
    ok=$2
    detail=$3
    required=${4:-1}
    if [ "$ok" = "1" ]; then
        mark="[ OK ]"
    elif [ "$required" = "1" ]; then
        mark="[FAIL]"
        failed="$failed $name"
    else
        mark="[WARN]"
        missing_optional="$missing_optional $name"
    fi
    printf '%s %-15s %s\n' "$mark" "$name" "$detail"
}

# --- JDK 25+ ---------------------------------------------------------------
if command -v java >/dev/null 2>&1; then
    java_version=$(java -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')
    java_major=$(printf '%s' "$java_version" | cut -d. -f1)
    if [ -n "$java_major" ] && [ "$java_major" -ge 25 ] 2>/dev/null; then
        check "JDK" 1 "Java $java_major found; need 25 or newer"
    else
        check "JDK" 0 "found Java ${java_version:-unknown}; need 25 or newer"
    fi
else
    check "JDK" 0 "java not on PATH; install JDK 25 or newer"
fi

# --- Git -------------------------------------------------------------------
if command -v git >/dev/null 2>&1; then
    check "Git" 1 "$(git --version)"
else
    check "Git" 0 "git not on PATH"
fi

# --- Docker engine and Compose --------------------------------------------
if command -v docker >/dev/null 2>&1; then
    if server_version=$(docker version --format '{{.Server.Version}}' 2>/dev/null) && [ -n "$server_version" ]; then
        check "Docker engine" 1 "server $server_version"
        if compose_version=$(docker compose version --short 2>/dev/null); then
            check "Docker Compose" 1 "plugin $compose_version"
        else
            check "Docker Compose" 0 "docker compose plugin not available"
        fi
    else
        check "Docker engine" 0 "docker is installed but the engine is not running"
        check "Docker Compose" 0 "skipped because the Docker engine is not running"
    fi
else
    check "Docker engine" 0 "docker not on PATH; install Docker Desktop / Docker Engine"
    check "Docker Compose" 0 "docker compose plugin not found"
fi

# --- Maven Wrapper ---------------------------------------------------------
if [ -f "$ROOT/backend/mvnw" ]; then
    mvn_output=$(cd "$ROOT/backend" && ./mvnw -B --version 2>&1 || true)
    mvn_line=$(printf '%s\n' "$mvn_output" | grep -m1 'Apache Maven' || true)
    if printf '%s\n' "$mvn_output" | grep -q 'Apache Maven 3\.9\.16'; then
        check "Maven Wrapper" 1 "$mvn_line"
    else
        check "Maven Wrapper" 0 "backend/mvnw did not report Maven 3.9.16"
    fi
else
    check "Maven Wrapper" 0 "backend/mvnw not found"
fi

# --- Node.js (optional until Phase 2) -------------------------------------
if command -v node >/dev/null 2>&1; then
    check "Node.js" 1 "$(node --version) (needed from Phase 2)" 0
else
    check "Node.js" 0 "not installed yet (needed from Phase 2)" 0
fi

# --- Local environment file ------------------------------------------------
if [ ! -f "$ROOT/.env" ]; then
    cp "$ROOT/.env.example" "$ROOT/.env"
    check ".env" 1 "created from .env.example"
else
    check ".env" 1 "already exists (left untouched)"
fi

if [ -n "$failed" ]; then
    printf '\nBootstrap failed: missing or broken prerequisites:%s\n' "$failed" >&2
    exit 1
fi

# --- Optional: start local infrastructure ----------------------------------
if [ "$START_INFRA" = "1" ]; then
    printf '\nStarting local infrastructure (PostgreSQL, SeaweedFS, Mailpit)...\n'
    docker compose -f infra/compose.yaml up -d
    printf 'Local infrastructure started. Check it with: docker compose -f infra/compose.yaml ps\n'
fi

printf '\nAll required prerequisites are ready.\n'
printf 'Next:\n'
printf '  cd backend\n'
printf '  ./mvnw -B clean verify     # formatting, static checks, tests, jar\n'
printf '  ./mvnw -B spring-boot:run  # http://localhost:8080/actuator/health\n'
if [ "$START_INFRA" = "0" ]; then
    printf '  ./scripts/bootstrap.sh --start-infra   # or: docker compose -f infra/compose.yaml up -d\n'
fi

# syntax=docker/dockerfile:1

# Runtime image for the executable jar built and tested by Maven.
#
# Build the jar first (locally `.\mvnw.cmd -B clean verify`, in Jenkins the
# `clean verify` stage), then build the image from the backend/ directory:
#
#   docker build -t laundry-backend:local -f backend/Dockerfile backend
#
# Base image note: this uses the Temurin 25 JDK because that image is already
# available in the local/offline development environment. On a host with
# normal registry access `eclipse-temurin:25-jre` is the better runtime base
# (same JVM, roughly 100 MB smaller, no compiler tools). Switching is a
# one-line change in the FROM below.
FROM eclipse-temurin:25-jdk AS runtime

# The application runs as an unprivileged system user, not root.
RUN groupadd --system laundry \
    && useradd --system --gid laundry --no-create-home --home-dir /app laundry

WORKDIR /app

# The Spring Boot repackaged jar is executable and contains all dependencies.
COPY --chown=laundry:laundry target/laundry-backend-*.jar /app/app.jar

USER laundry

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

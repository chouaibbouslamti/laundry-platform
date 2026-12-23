# syntax=docker/dockerfile:1

# --- Build stage: compile and package with the pinned Maven Wrapper ----------
FROM eclipse-temurin:25-jdk AS build

WORKDIR /workspace

# Copy only what the dependency download needs first, so Docker caches it.
COPY mvnw ./
COPY .mvn .mvn
RUN chmod +x mvnw

# Resolve the POM and all dependencies in one cacheable layer.
COPY pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

# Now copy the source and build the executable jar. Tests run in Jenkins
# before this stage; formatting and static checks still run here.
COPY src ./src
RUN ./mvnw -B -DskipTests package

# --- Runtime stage: small JRE image, non-root user ---------------------------
FROM eclipse-temurin:25-jre AS runtime

RUN groupadd --system laundry \
    && useradd --system --gid laundry --no-create-home --home-dir /app laundry

WORKDIR /app

# The Spring Boot repackaged jar is executable and contains all dependencies.
COPY --from=build --chown=laundry:laundry /workspace/target/laundry-backend-*.jar /app/app.jar

USER laundry

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

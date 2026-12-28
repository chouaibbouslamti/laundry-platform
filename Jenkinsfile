// Jenkins Declarative Pipeline for the Laundry Platform.
//
// A Multibranch Pipeline job (or a Pipeline job using "Pipeline script from
// SCM") reads this file from the repository. Stages follow the CI/CD gates in
// the architecture plan: format and static checks, tests, package, image,
// smoke test. The agent must provide JDK 25+, Git, and Docker (the local
// Jenkins image in infra/jenkins/ does).
//
// Later steps add the scan and deploy-to-staging stages once the registry and
// staging host exist (Phase 0 item 3).

pipeline {
    agent any

    options {
        timestamps()
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    environment {
        // Never print ANSI colour codes in Jenkins console output.
        MAVEN_OPTS = "-Dstyle.color=never -Dmaven.repo.local=${env.JENKINS_HOME}/.m2/repository"
        // Keep Maven Wrapper distributions and artifacts in the persistent
        // Jenkins home so later builds do not re-download dependencies.
        MAVEN_USER_HOME = "${env.JENKINS_HOME}/.m2"
        // Use BuildKit (buildx is installed in infra/jenkins/Dockerfile):
        // faster builds, cache mounts and shared build cache on the Docker host.
        DOCKER_BUILDKIT = '1'
        IMAGE_TAG = "build-${env.BUILD_NUMBER}"
    }

    stages {
        stage('Checkout') {
            steps {
                cleanWs()
                checkout scm
            }
        }

        stage('Toolchain') {
            steps {
                sh 'java -version'
                sh './backend/mvnw -B --version'
            }
        }

        stage('Format') {
            steps {
                sh 'cd backend && ./mvnw -B spotless:check'
            }
        }

        stage('Build and test') {
            steps {
                // validate: enforcer (JDK/Maven versions) + Spotless check
                // compile: javac release 25, -Xlint:all, Error Prone
                // test: surefire runs JUnit 5 tests
                // package: executable Spring Boot jar
                sh 'cd backend && ./mvnw -B clean verify'
            }
        }

        stage('Archive artifact') {
            steps {
                archiveArtifacts artifacts: 'backend/target/laundry-backend-*.jar', fingerprint: true
            }
        }

        stage('Container image') {
            steps {
                // The jar was built and tested in the previous stage; the
                // Dockerfile packages it into a small non-root runtime image.
                sh 'docker build -t "laundry-backend:${IMAGE_TAG}" -f backend/Dockerfile backend'
                sh 'docker image inspect "laundry-backend:${IMAGE_TAG}" --format "built {{.RepoTags}} ({{.Size}} bytes)"'
            }
        }

        stage('Image smoke test') {
            steps {
                // The app needs PostgreSQL: start an ephemeral PostgreSQL 18 +
                // PostGIS container and the built image on a per-build Docker
                // network. Flyway migrates the empty database when the app
                // boots, so "UP" also proves the datasource and migrations work
                // in the packaged image. This needs no helper image and works
                // on any Docker host.
                sh '''
                    set -eu
                    suffix="${BUILD_NUMBER}"
                    network="laundry-smoke-net-${suffix}"
                    db="laundry-smoke-db-${suffix}"
                    name="laundry-smoke-${suffix}"
                    cleanup() {
                        docker rm -f "$name" "$db" >/dev/null 2>&1 || true
                        docker network rm "$network" >/dev/null 2>&1 || true
                    }
                    trap cleanup EXIT

                    docker network create "$network" >/dev/null
                    docker run -d --name "$db" --network "$network" \
                        --network-alias postgres \
                        -e POSTGRES_DB=laundry \
                        -e POSTGRES_USER=laundry \
                        -e POSTGRES_PASSWORD=change-me-smoke \
                        postgis/postgis:18-3.7 >/dev/null
                    i=0
                    until docker exec "$db" pg_isready -U laundry -d laundry >/dev/null 2>&1; do
                        i=$((i + 1))
                        if [ "$i" -ge 30 ]; then
                            echo "PostgreSQL smoke container did not become ready; logs:"
                            docker logs "$db" || true
                            exit 1
                        fi
                        sleep 2
                    done

                    docker run -d --name "$name" --network "$network" \
                        -e DB_HOST=postgres \
                        -e POSTGRES_PORT=5432 \
                        -e POSTGRES_DB=laundry \
                        -e POSTGRES_USER=laundry \
                        -e POSTGRES_PASSWORD=change-me-smoke \
                        "laundry-backend:${IMAGE_TAG}" >/dev/null
                    i=0
                    while [ "$i" -lt 45 ]; do
                        body=$(docker exec "$name" timeout 5 bash -c '
                            exec 3<>/dev/tcp/127.0.0.1/8080
                            printf "GET /actuator/health HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3
                            cat <&3
                        ' 2>/dev/null || true)
                        if echo "$body" | grep -q '"status":"UP"'; then
                            echo "Smoke test passed: $(echo "$body" | tr -d '\r' | tail -n 1)"
                            exit 0
                        fi
                        i=$((i + 1))
                        sleep 2
                    done
                    echo "Smoke test failed; app logs:"
                    docker logs "$name" || true
                    echo "Database logs:"
                    docker logs "$db" || true
                    exit 1
                '''
            }
        }
    }

    post {
        always {
            // Publish JUnit results even when an earlier stage failed.
            junit testResults: 'backend/target/surefire-reports/TEST-*.xml', allowEmptyResults: true
        }
        success {
            echo "Pipeline passed: jar archived, image laundry-backend:${env.IMAGE_TAG} built and smoke-tested against PostgreSQL."
        }
        failure {
            echo "Pipeline failed; check the failing stage above. Local reproduction: cd backend && ./mvnw -B clean verify"
        }
    }
}

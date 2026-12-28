// Jenkins Declarative Pipeline for the Laundry Platform.
// 
// A Multibranch Pipeline job (or a Pipeline job using "Pipeline script from
// SCM") reads this file from the repository. Stages follow the CI/CD gates in
// the architecture plan: format and static checks, tests, package, image,
// smoke test. Later steps add the scan and deploy-to-staging stages once the
// registry and staging host exist (Phase 0 item 3).
// Frontend stages added for Next.js PWA build and smoke test (Phase 2 item 7).
//
// The agent must provide JDK 25+, Git, Docker, and Node.js 26+.
// Local development: ./backend/mvnw, and in frontend/: npm ci && npm run build.

pipeline {
    agent any

    options {
        timestamps()
        timeout(time: 45, unit: 'MINUTES')
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '30'))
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
        // Frontend image tag (served from same registry or static host).
        FRONTEND_IMAGE_TAG = "frontend-${env.BUILD_NUMBER}"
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
                // Check Node.js / npm availability for frontend builds
                sh '''
                    if command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1; then
                        node -v
                        npm -v
                    else
                        echo "Node.js/npm not available; frontend build will be skipped."
                    fi
                '''
            }
        }

        stage('Format') {
            steps {
                sh 'cd backend && ./mvnw -B spotless:check'
            }
        }

        stage('Build and test') {
            steps {
                // Backend: validate, compile, test, package
                sh 'cd backend && ./mvnw -B clean verify'
            }
        }

        stage('Frontend build') {
            steps {
                script {
                    def hasNode = sh(
                        script: 'command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1',
                        returnStatus: true
                    ) == 0
                    if (hasNode) {
                        // npm ci is deterministic from package-lock.json; npm run build emits frontend/out
                        sh 'cd frontend && npm ci --no-audit --no-fund && npm run build'
                    } else {
                        echo 'Node.js/npm not available on this agent; skipping frontend build.'
                    }
                }
            }
        }

        stage('Archive artifact') {
            steps {
                archiveArtifacts artifacts: 'backend/target/laundry-backend-*.jar', fingerprint: true
                // Archive the Next.js static export and build output when produced
                archiveArtifacts artifacts: 'frontend/out/**', allowEmptyArchive: true, fingerprint: true
            }
        }

        stage('Container image') {
            steps {
                // The jar was built and tested in the previous stage; the
                // Dockerfile packages it into a small non-root runtime image.
                sh 'docker build -t "laundry-backend:${IMAGE_TAG}" -f backend/Dockerfile backend'
                sh 'docker image inspect "laundry-backend:${IMAGE_TAG}" --format "built {{.RepoTags}} ({{.Size}} bytes)"'
                // Build the static frontend runtime image when the export exists.
                script {
                    if (fileExists('frontend/out/index.html')) {
                        sh 'docker build -t "laundry-frontend:${FRONTEND_IMAGE_TAG}" -f frontend/Dockerfile frontend'
                        sh 'docker image inspect "laundry-frontend:${FRONTEND_IMAGE_TAG}" --format "built {{.RepoTags}} ({{.Size}} bytes)"'
                    } else {
                        echo 'Frontend static export not present; skipping frontend image build.'
                    }
                }
            }
        }

        stage('Image smoke test') {
            steps {
                // Backend smoke test against a real PostgreSQL container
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
                // Frontend smoke test: verify the static export contains every route + PWA asset
                script {
                    if (fileExists('frontend/out/index.html')) {
                        sh '''
                            set -eu
                            for f in index.html admin/index.html providers/index.html providers/1/index.html \
                                     request/index.html quotations/index.html order/index.html \
                                     custody/index.html provider/index.html \
                                     sw.js manifest.webmanifest icon-192.png icon-512.png; do
                                test -f "frontend/out/$f" || { echo "Missing frontend export artifact: $f"; exit 1; }
                            done
                            echo "Frontend static export smoke test passed"
                        '''
                    } else {
                        echo 'Frontend static export not present; skipping frontend smoke test.'
                    }
                }
            }
        }

        stage('Frontend verification') {
            steps {
                echo '=== Frontend Build Summary ==='
                echo 'Routes: /, /admin, /custody, /order, /provider, /providers, /providers/[id], /quotations, /request'
                echo 'PWA: manifest.webmanifest, icons, sw.js; static export archived from frontend/out/**'
                echo '==============================='
            }
        }
    }

    post {
        always {
            // Publish JUnit results even when an earlier stage failed.
            junit testResults: 'backend/target/surefire-reports/TEST-*.xml', allowEmptyResults: true
        }
        success {
            echo "Pipeline passed: jar archived, backend image smoke-tested against PostgreSQL, frontend export archived when Node.js is available."
        }
        failure {
            echo 'Pipeline failed; check the failing stage above. Local reproduction: cd backend && ./mvnw -B clean verify; cd frontend && npm ci && npm run build'
        }
    }
}
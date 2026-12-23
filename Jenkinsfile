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
                sh 'docker build -t "laundry-backend:${IMAGE_TAG}" -f backend/Dockerfile backend'
                sh 'docker image inspect "laundry-backend:${IMAGE_TAG}" --format "built {{.RepoTags}} ({{.Size}} bytes)"'
            }
        }

        stage('Image smoke test') {
            steps {
                // Start the image on an isolated container network namespace; a
                // helper container shares it so the check works on any Docker
                // host (including this Jenkins container using the host socket).
                sh '''
                    set -eu
                    name="laundry-smoke-${BUILD_NUMBER}"
                    trap 'docker rm -f "$name" >/dev/null 2>&1 || true' EXIT
                    docker run -d --name "$name" "laundry-backend:${IMAGE_TAG}" >/dev/null
                    i=0
                    while [ "$i" -lt 30 ]; do
                        body=$(docker run --rm --network "container:$name" \
                            curlimages/curl:8.24.0 -fsS \
                            http://localhost:8080/actuator/health 2>/dev/null || true)
                        if echo "$body" | grep -q '"status":"UP"'; then
                            echo "Smoke test passed: $body"
                            exit 0
                        fi
                        i=$((i + 1))
                        sleep 2
                    done
                    echo "Smoke test failed; container logs:"
                    docker logs "$name" || true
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
            echo "Pipeline passed: jar archived, image laundry-backend:${env.IMAGE_TAG} built and smoke-tested."
        }
        failure {
            echo "Pipeline failed; check the failing stage above. Local reproduction: cd backend && ./mvnw -B clean verify"
        }
    }
}

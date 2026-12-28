# Jenkins controller with the tools our Jenkinsfile needs on the build agent.
# JDK 25 comes from the base image; git, curl and unzip let the Maven Wrapper
# run; the Docker CLI talks to the Docker socket mounted by compose.yaml, and
# the buildx plugin enables BuildKit for `docker build`.
#
# buildx is copied from Docker's official binary image (pinned by digest) so
# the image needs no GitHub download at build time. It is buildx 0.39.1.
FROM docker/buildx-bin@sha256:65035f720fc63f266620394a62edcde2318b3611ceb50b77af984578d011a0d6 AS buildx-bin

FROM jenkins/jenkins:lts-jdk25

ARG DOCKER_CLI_VERSION=29.9.3
# Node.js from the official Linux x64 distribution; matches the frontend build toolchain.
ARG NODE_VERSION=26.15.1

USER root

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl git unzip xz-utils libatomic1 \
    && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL "https://download.docker.com/linux/static/stable/x86_64/docker-${DOCKER_CLI_VERSION}.tgz" \
       | tar -xz -C /usr/local/bin --strip-components=1 docker/docker \
    && curl -fsSL "https://nodejs.org/dist/v${NODE_VERSION}/node-v${NODE_VERSION}-linux-x64.tar.xz" \
       | tar -xJ -C /usr/local --strip-components=1 --no-same-owner \
    && node -v && npm -v

# Plugin list is resolved and installed at image build time.
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

RUN mkdir -p /usr/local/libexec/docker/cli-plugins
COPY --from=buildx-bin /buildx /usr/local/libexec/docker/cli-plugins/docker-buildx
RUN chmod +x /usr/local/libexec/docker/cli-plugins/docker-buildx

USER jenkins

# Jenkins controller with the tools our Jenkinsfile needs on the build agent.
# JDK 25 comes from the base image; git and unzip let the Maven Wrapper run;
# the Docker CLI talks to the Docker socket mounted by compose.yaml.
FROM jenkins/jenkins:lts-jdk25

ARG DOCKER_CLI_VERSION=29.9.3

USER root

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl git unzip \
    && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL "https://download.docker.com/linux/static/stable/x86_64/docker-${DOCKER_CLI_VERSION}.tgz" \
       | tar -xz -C /usr/local/bin --strip-components=1 docker/docker

# Plugin list is resolved and installed at image build time.
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

USER jenkins

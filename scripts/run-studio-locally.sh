#!/usr/bin/env bash
# Starts the workspace studio's admin UI on a local test world (Keycloak, PostgreSQL 18 with the token validator, the
# real gateway, a local cluster) for a person to try it in a browser; Ctrl+C stops it and its world.
# Needs Docker, about 6 GiB of free memory, and the line "127.0.0.1 keycloak" in /etc/hosts, since Keycloak names
# itself keycloak:8080. Run it through guarded-run on this laptop:
#   guarded-run --name studio --cap 6G -- scripts/run-studio-locally.sh
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=scripts/testcontainers-env.sh
source scripts/testcontainers-env.sh
./mvnw -B -ntp -q install -Psql-gateway-composer -pl semantic-graph-gateway-it -am -DskipTests -DskipITs
exec ./mvnw -B -ntp -q -Psql-gateway-composer -pl semantic-graph-gateway-it \
  org.codehaus.mojo:exec-maven-plugin:3.6.3:java -Dexec.classpathScope=test \
  -Dexec.mainClass=net.skycomposer.semanticgraph.gateway.workspaces.StudioDevLauncher \
  "-Dsgc.gateway.jar=$PWD/semantic-graph-gateway-it/target/sgc-gateway/sgc-gateway.jar"

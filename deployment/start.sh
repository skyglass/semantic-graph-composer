#!/usr/bin/env bash
# Deploys Money Trail and its gateways (guide doc/user-guide/deploy-safely.md).
#
# Usage: deployment/start.sh <target> <mode>
#   target  local: Docker Compose on this machine (aws comes with deploy-the-demo-to-aws)
#   mode    infra   the machines and networks; local needs none
#           images  builds the gateway's and Money Trail's images from the pinned gateway and this checkout
#           app     generates the secrets once and starts every service at the releases recorded last
#           all     images, then app
# Needs: Docker or podman with Docker Compose, a JDK 25, openssl; heavy: run it through guarded-run.
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
mode="${2:-}"

images() {
    local version jar work
    version="$(sed -n 's:.*<sql-gateway-composer.version>\(.*\)</sql-gateway-composer.version>.*:\1:p' "$ROOT/parent/pom.xml")"
    jar="$HOME/.m2/repository/net/skycomposer/sgc/sgc-gateway/$version/sgc-gateway-$version.jar"
    if [[ ! -f "$jar" ]]; then
        log "Building the pinned SQL Gateway Composer $version once..."
        "$ROOT/scripts/build-pinned-gateway.sh"
    fi
    log "Building Money Trail's service..."
    "$ROOT/mvnw" -B -ntp -q -o -f "$ROOT/semantic-graph-demo/pom.xml" package -DskipTests
    work="$(mktemp -d)"
    trap 'rm -rf "$work"' RETURN
    mkdir -p "$work/gateway" "$work/money-trail"
    cp "$jar" "$work/gateway/sgc-gateway.jar"
    cp "$ROOT"/semantic-graph-demo/target/semantic-graph-demo-*-service.jar "$work/money-trail/money-trail.jar"
    printf 'FROM eclipse-temurin:25-jre\nCOPY sgc-gateway.jar /app/sgc-gateway.jar\n' > "$work/gateway/Dockerfile"
    printf 'FROM eclipse-temurin:25-jre\nCOPY money-trail.jar /app/money-trail.jar\nUSER 1000\n' > "$work/money-trail/Dockerfile"
    docker build -q --load -t "semantic-graph-local/sgc-gateway:$version" "$work/gateway" > /dev/null
    docker build -q --load -t semantic-graph-local/money-trail:latest "$work/money-trail" > /dev/null
    log "Built the images semantic-graph-local/sgc-gateway:$version and semantic-graph-local/money-trail:latest."
}

app() {
    "$DEPLOYMENT/secrets.sh" local
    log "Starting the databases and the transaction log..."
    compose up -d --wait pg-config pg-reference seaweedfs
    # The gateways' bucket, created with SeaweedFS's own shell: no S3 client, and no cloud credential, is needed.
    # It exists already when the data volumes were kept.
    if ! created="$(compose exec -T seaweedfs sh -c 'echo "s3.bucket.create -name sgc-gateway" | weed shell' 2>&1)" \
        && [[ "$created" != *"already exists"* ]]; then
        echo "$created" >&2
        exit 1
    fi
    log "Starting the gateways..."
    compose up -d gw-1 gw-2 gw-3
    for gateway in gw-1 gw-2 gw-3; do await_healthy "$gateway"; done
    log "Starting Money Trail at releases $(release_of money-trail-1) and $(release_of money-trail-2)..."
    # One instance first: it applies its release's migrations through the gateway before the other starts.
    compose up -d money-trail-1
    await_healthy money-trail-1
    compose up -d money-trail-2 traefik
    await_healthy money-trail-2
    await_healthy traefik
    log "Money Trail answers on $MONEY_TRAIL_URL (release: curl $MONEY_TRAIL_URL/release)."
}

case "$mode" in
    infra) log "The local target needs no infrastructure." ;;
    images) images ;;
    app) app ;;
    all) images; app ;;
    *) echo "Usage: $0 local infra|images|app|all" >&2; exit 2 ;;
esac

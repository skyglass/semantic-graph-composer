#!/usr/bin/env bash
# Rolls Money Trail out to a release through every gateway instance, without a pause (skill
# roll-out-a-new-version-through-the-gateway, ADR-29): the gateways are ready; one instance of Money Trail restarts at
# the new release and applies its migrations through the gateway with Flyway; the new schema version shows through every
# gateway instance; the other instance restarts; the smoke checks run; the deployed release is recorded. Traefik sends
# requests only to a ready instance, so the service keeps answering.
#
# Usage: deployment/publish-and-redeploy.sh <target> <release> [--no-images]
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
release="${2:?Name the release, such as 2.}"
if [[ "${3:-}" != --no-images ]]; then
    "$DEPLOYMENT/start.sh" local images
fi

for gateway in gw-1 gw-2 gw-3; do
    if [[ -n "$(compose ps -q --status running "$gateway")" ]]; then await_healthy "$gateway"; fi
done

roll() {
    local instance="$1"
    log "Rolling $instance to release $release..."
    record_release "$instance" "$release"
    compose up -d --no-deps "$instance"
    await_healthy "$instance"
}

roll money-trail-1
# Every running gateway instance shows the release's schema version to Money Trail's login.
for gateway in gw-1 gw-2 gw-3; do
    if [[ -z "$(compose ps -q --status running "$gateway")" ]]; then
        log "$gateway is not running; skipped."
        continue
    fi
    shown="$("$DEPLOYMENT/schema-version.sh" local "$gateway")"
    if [[ "$shown" != "$release" ]]; then
        echo "$gateway shows schema version '$shown', not $release." >&2
        exit 1
    fi
    log "$gateway shows schema version $release."
done
roll money-trail-2
"$DEPLOYMENT/smoke.sh" local "$release"
log "Deployed release $release of Money Trail."

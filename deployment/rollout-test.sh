#!/usr/bin/env bash
# The end-to-end rollout test (ADR-32) on a fresh local deployment: Money Trail at release 1 under a write load, the
# gateway killed and started again, the rollout to release 2, and a restart of the gateway at release 2; no
# acknowledged write is lost, the gateway shows release 2 after its restart, Money Trail answers again once the gateway
# is ready, and no generated secret is in the history, the logs, or this run's output. Writes sent while the gateway is
# down are refused, never acknowledged; their server errors are reported. Heavy: run it through guarded-run. It removes the local deployment's data first.
#
# Usage: deployment/rollout-test.sh <target>
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
output="$(mktemp)"
trap 'rm -f "$output"' EXIT
{
    "$DEPLOYMENT/destroy.sh" local --data
    "$DEPLOYMENT/start.sh" local all
    "$DEPLOYMENT/smoke.sh" local 1
    "$DEPLOYMENT/load.sh" local start
    sleep 5
    log "Killing the gateway while Money Trail writes..."
    compose kill gw-1
    sleep 5
    log "Starting the gateway again..."
    compose up -d --no-deps gw-1
    await_healthy gw-1
    "$DEPLOYMENT/publish-and-redeploy.sh" local 2 --no-images
    log "Restarting the gateway at release 2..."
    compose restart gw-1
    await_healthy gw-1
    shown="$("$DEPLOYMENT/schema-version.sh" local gw-1)"
    [[ "$shown" == 2 ]] || { echo "gw-1 shows schema version '$shown', not 2, after its restart." >&2; exit 1; }
    await_healthy money-trail-1
    await_healthy money-trail-2
    sleep 5
    "$DEPLOYMENT/load.sh" local stop
    "$DEPLOYMENT/load.sh" local check
} 2>&1 | tee "$output"
"$DEPLOYMENT/check-for-leaked-secrets.sh" local "$output"
log "The rollout test passed."

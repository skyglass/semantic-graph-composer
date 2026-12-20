#!/usr/bin/env bash
# The end-to-end rollout test (ADR-32) on a fresh local deployment: Money Trail at release 1 under a write load, one
# gateway instance killed, the rollout to release 2, the instance started again; no acknowledged write is lost, every
# gateway instance is ready and shows release 2, and no generated secret is in the history, the logs, or this run's
# output. Heavy: run it through guarded-run. It removes the local deployment's data first.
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
    log "Killing gw-2 while Money Trail writes..."
    compose kill gw-2
    sleep 5
    "$DEPLOYMENT/publish-and-redeploy.sh" local 2 --no-images
    log "Starting gw-2 again..."
    compose up -d --no-deps gw-2
    await_healthy gw-2
    shown="$("$DEPLOYMENT/schema-version.sh" local gw-2)"
    [[ "$shown" == 2 ]] || { echo "gw-2 shows schema version '$shown', not 2, after its restart." >&2; exit 1; }
    sleep 5
    "$DEPLOYMENT/load.sh" local stop
    "$DEPLOYMENT/load.sh" local check
} 2>&1 | tee "$output"
"$DEPLOYMENT/check-for-leaked-secrets.sh" local "$output"
log "The rollout test passed."

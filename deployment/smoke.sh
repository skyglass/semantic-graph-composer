#!/usr/bin/env bash
# The smoke checks of a deployed release, through Traefik: the release answers, accounts open, a transfer is booked
# once and a report answers (both from release 2: release 1's transfers have no version, and the reports read
# release 2's columns).
#
# Usage: deployment/smoke.sh <target> <release>
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
release="${2:?Name the release, such as 2.}"

call() {
    local method="$1" path="$2" body="${3:-}" answer
    answer="$(curl -s -m 60 -o /dev/null -w '%{http_code}' -X "$method" -H 'Content-Type: application/json' \
        ${body:+--data "$body"} "$MONEY_TRAIL_URL$path")"
    echo "$answer"
}
expect() {
    if [[ "$1" != "$2" ]]; then
        echo "Smoke check failed: $3 answered $1, not $2." >&2
        exit 1
    fi
}

answered="$(curl -s -m 60 "$MONEY_TRAIL_URL/release" | jq -r .release)"
expect "$answered" "$release" "GET /release"
stamp="$(date +%s%N)"
expect "$(call POST /accounts "{\"accountNumber\": \"SMOKE-$stamp-A\", \"balance\": 10}")" 201 "opening an account"
expect "$(call POST /accounts "{\"accountNumber\": \"SMOKE-$stamp-B\", \"balance\": 0}")" 201 "opening an account"
if ((release >= 2)); then
    transfer="$(cat /proc/sys/kernel/random/uuid)"
    body="{\"source\": \"SMOKE-$stamp-A\", \"target\": \"SMOKE-$stamp-B\", \"amount\": 4}"
    expect "$(call PUT "/transfers/$transfer" "$body")" 200 "a transfer"
    call PUT "/transfers/$transfer" "$body" > /dev/null
    expect "$(curl -s -m 60 "$MONEY_TRAIL_URL/transfers/$transfer" | jq -r .stored)" 1 "the resent transfer"
    expect "$(call GET /reports/monthly-cash-flow)" 200 "the report monthly-cash-flow"
fi
log "The smoke checks of release $release passed."

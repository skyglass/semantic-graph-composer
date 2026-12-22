#!/usr/bin/env bash
# Keeps Money Trail writing through Traefik while a rollout runs, and checks afterwards that nothing it acknowledged
# was lost. "start" opens accounts (a write every release can do) until "stop", recording each acknowledged one;
# "check" finds every acknowledged account once more, with its balance, and reports every server error.
#
# Usage: deployment/load.sh <target> start|stop|check
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
readonly LOAD="$STATE/load"

case "${2:-}" in
    start)
        rm -rf "$LOAD"
        mkdir -p "$LOAD"
        (
            n=0
            run="$(date +%s)"
            while [[ ! -f "$LOAD/stop" ]]; do
                n=$((n + 1))
                account="LOAD-$run-$n"
                code="$(curl -s -o /dev/null -w '%{http_code}' -m 40 -X POST -H 'Content-Type: application/json' \
                    --data "{\"accountNumber\": \"$account\", \"balance\": 1}" "$MONEY_TRAIL_URL/accounts" || true)"
                echo "$account $code" >> "$LOAD/answers"
                if [[ "$code" == 201 ]]; then echo "$account" >> "$LOAD/acknowledged"; fi
            done
            touch "$LOAD/stopped"
        ) &
        log "Writing to Money Trail; answers in $LOAD/answers."
        ;;
    stop)
        touch "$LOAD/stop"
        for ((waited = 0; waited < 60; waited++)); do
            if [[ -f "$LOAD/stopped" ]]; then break; fi
            sleep 1
        done
        log "Stopped writing: $(wc -l < "$LOAD/answers") answers, $(wc -l < "$LOAD/acknowledged" 2> /dev/null || echo 0) acknowledged."
        ;;
    check)
        acknowledged=0 lost=0
        while read -r account; do
            acknowledged=$((acknowledged + 1))
            balance="$(curl -s "$MONEY_TRAIL_URL/accounts/$account" | jq -r '.balance // empty')"
            if [[ "$balance" != 1 ]]; then
                lost=$((lost + 1))
                echo "Lost: $account (balance '$balance')." >&2
            fi
        done < "$LOAD/acknowledged"
        log "$acknowledged acknowledged accounts, $lost lost; answers by status: $(cut -d' ' -f2 "$LOAD/answers" | sort | uniq -c | tr -s ' ' | tr '\n' ',')"
        failed="$(cut -d' ' -f2 "$LOAD/answers" | grep -c '^5' || true)"
        if ((failed > 0)); then
            # Reported, not failed: a write sent while the one gateway instance is down or restarting is refused, and
            # never acknowledged (several instances come with SQL Gateway Composer's support for them).
            echo "Warning: $failed requests answered a server error (sent while the gateway was down or restarting)." >&2
        fi
        if ((acknowledged == 0 || lost > 0)); then exit 1; fi
        ;;
    *) echo "Usage: $0 local start|stop|check" >&2; exit 2 ;;
esac

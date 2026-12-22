# shellcheck shell=bash
# shellcheck disable=SC2034 # the scripts that source it use its constants
# The functions every deployment script shares (backlog issue deploy-the-demo-and-its-gateways-through-a-safe-pipeline,
# guide doc/user-guide/deploy-safely.md). Sourced, never run. Only the target "local" exists so far: Docker Compose on
# this machine, with secrets generated here; the target "aws" comes with deploy-the-demo-to-aws.
# No function prints a secret: they pass secrets only as files the containers mount.

DEPLOYMENT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$DEPLOYMENT/.." && pwd)"
readonly DEPLOYMENT ROOT
readonly PROJECT=semantic-graph-local
# Outside the repository, readable by its owner only; kept across restarts so the data volumes keep their logins.
readonly STATE="${XDG_STATE_HOME:-$HOME/.local/state}/semantic-graph/local"
readonly SECRETS="$STATE/secrets"
readonly RELEASES="$STATE/releases"
readonly MONEY_TRAIL_URL="http://localhost:${MONEY_TRAIL_PORT:-8088}"

# The target, the first argument of every script; only "local" so far.
require_target() {
    case "${1:-}" in
        local) ;;
        aws) echo "The target aws comes with the backlog issue deploy-the-demo-to-aws, which the maintainer runs." >&2; exit 2 ;;
        *) echo "Name the target first: local." >&2; exit 2 ;;
    esac
}

# Docker Compose on the deployment, with the paths and releases its file reads.
compose() {
    env SECRETS="$SECRETS" MONEY_TRAIL_RELEASE_1="$(release_of money-trail-1)" \
        MONEY_TRAIL_RELEASE_2="$(release_of money-trail-2)" \
        docker compose -p "$PROJECT" -f "$DEPLOYMENT/compose.yml" "$@"
}

# The release an instance of Money Trail runs: recorded by the last deployment, release 1 at first.
release_of() {
    if [[ -f "$RELEASES/$1" ]]; then cat "$RELEASES/$1"; else echo 1; fi
}

record_release() {
    mkdir -p "$RELEASES"
    echo "$2" > "$RELEASES/$1"
}

# Waits until a service of the deployment reports healthy.
await_healthy() {
    local service="$1" seconds="${2:-180}" container state
    for ((waited = 0; waited < seconds; waited += 2)); do
        container="$(compose ps -q "$service")"
        if [[ -n "$container" ]]; then
            state="$(docker inspect --format '{{.State.Health.Status}}' "$container" 2> /dev/null || true)"
            if [[ "$state" == healthy ]]; then
                return 0
            fi
        fi
        sleep 2
    done
    echo "$service is not healthy after ${seconds}s; see: docker compose -p $PROJECT logs $service" >&2
    return 1
}

log() {
    echo "[$(date -u +%H:%M:%S)] $*"
}

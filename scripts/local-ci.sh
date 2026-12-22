#!/usr/bin/env bash
# The check of every change before its merge (ADR-37): the secret gates (ADR-47), the library with every unit, Cucumber, and integration test
# through a real gateway, the trace, and the demo, as the daily CI build ci-build.yml runs them on main.
# It stops at the first failure and lists the warnings of each step, which must be fixed or explained in the pull
# request.
#
# Usage: scripts/local-ci.sh [--affected]
#   --affected  a change of documents or skills only (nothing outside *.md, doc/, .claude/ since origin/main) runs the
#               trace alone; any other change runs everything
# Needs: JDK 25, Docker or podman, and the pinned gateway in ~/.m2 (scripts/build-pinned-gateway.sh).
# Runs under guarded-run (guard-laptop-memory) when it is installed: it starts only with enough free memory.
set -euo pipefail

if [[ -z "${LOCAL_CI_GUARDED:-}" ]] && command -v guarded-run > /dev/null; then
    export LOCAL_CI_GUARDED=1
    exec guarded-run --name semantic-graph-local-ci --cap 6G -- "$0" "$@"
fi

# Internal runs send no telemetry.
export TESTCONTAINERS_CHECKS_DISABLE=true

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PROJECT_ROOT
readonly LOGS="${LOCAL_CI_LOGS:-$(mktemp -d "${TMPDIR:-/tmp}/local-ci.XXXXXX")}"
readonly WARNINGS='\[WARNING\]|WARNING:|warning:'
readonly MAVEN=(./mvnw --batch-mode --no-transfer-progress)

affected=false
for option in "$@"; do
    case "$option" in
        --affected) affected=true ;;
        *) echo "Usage: $0 [--affected]" >&2; exit 2 ;;
    esac
done

run_step() {
    local name="$1"; shift
    local start=$SECONDS log="$LOGS/$name.log" count
    if "$@" > "$log" 2>&1; then
        count="$(grep -cE "$WARNINGS" "$log" || true)"
        echo "ok     $name ($((SECONDS - start)) s, $count warning line(s))"
        [[ "$count" == 0 ]] || { grep -E "$WARNINGS" "$log" | sort -u | cut -c1-200 | head -20 || true; }
    else
        echo "FAILED $name ($((SECONDS - start)) s), log: $log"
        tail -40 "$log"
        exit 1
    fi
}

documents_only() {
    git fetch --quiet origin main
    local changed
    changed="$( { git diff --name-only origin/main...HEAD; git diff --name-only HEAD; git ls-files --others --exclude-standard; } | sort -u)"
    [[ -n "$changed" ]] && ! grep -vqE '(\.md$|^doc/|^\.claude/)' <<< "$changed"
}

trace() {
    "${MAVEN[@]}" -q verify -DskipTests -pl .
}

verify_library() {
    # shellcheck disable=SC1091
    source scripts/testcontainers-env.sh
    "${MAVEN[@]}" clean install -Psql-gateway-composer
}

verify_demo() {
    # Every test of the demo, and the story of its steps in the step's log.
    semantic-graph-demo/demo.sh --no-install
}

secrets() {
    # ADR-47: the whole history, and every gate proven with a canary; both fail when gitleaks is missing.
    scripts/check-for-secrets.sh
    scripts/test-secret-guard.sh
}

cd "$PROJECT_ROOT"
echo "Logs: $LOGS"
run_step secrets secrets
if [[ "$affected" == true ]] && documents_only; then
    run_step trace trace
    echo "Local CI (documents only) passed."
    exit 0
fi
run_step library verify_library
run_step demo verify_demo
echo "Local CI passed; ci-build.yml runs the same on main the next night."

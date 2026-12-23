#!/usr/bin/env bash
# The check of every change before its merge (ADR-37): the secret gates (ADR-47), the library with every unit, Cucumber, and integration test
# through a real gateway, the trace, and the demo, as the daily CI build ci-build.yml runs them on main.
# It stops at the first failure and lists the warnings of each step, which must be fixed or explained in the pull
# request.
#
# Usage: scripts/local-ci.sh [--affected]
#   --affected  a change of documents or skills only (nothing outside *.md, doc/, .claude/ since origin/main, scenarios
#               excepted) runs the trace alone; any other change runs every unit test, and of the tests through the
#               gateway and the demo only those the coverage map of the last full run links to the change, or
#               everything when the selection is unsure (ADR-49). A full run records the map in .coverage-map/.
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
readonly COVERAGE_MAP="$PROJECT_ROOT/.coverage-map"
# What the library step adds to its build, and whether the demo runs: a full run records the coverage map.
library_options=(-Pcoverage-map "-Dsemanticgraph.coverage-map=$COVERAGE_MAP.new/gateway")
demo_map="$COVERAGE_MAP.new/demo"
full=true
run_demo=true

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
    [[ -n "$changed" ]] && ! grep -vqE '(\.md$|^doc/|^\.claude/)' <<< "$changed" && ! grep -qE '\.feature$' <<< "$changed"
}

# ADR-49: selects the tests through the gateway and the demo by the coverage map of the last full run, which must have
# been recorded on this branch since its merge base with origin/main; everything runs when it is unsure.
select_tests() {
    local start commit changed selection tests
    start="$(date +%s%N)"
    if [[ ! -f "$COVERAGE_MAP/commit" ]]; then
        echo "Selection: everything (no coverage map; this full run records one)"
        return
    fi
    commit="$(cat "$COVERAGE_MAP/commit")"
    if ! git merge-base --is-ancestor "$(git merge-base origin/main HEAD)" "$commit" 2> /dev/null \
            || ! git merge-base --is-ancestor "$commit" HEAD 2> /dev/null; then
        echo "Selection: everything (the coverage map is older than the merge base with origin/main)"
        return
    fi
    changed="$( { git diff --name-only "$commit"; git ls-files --others --exclude-standard; } | sort -u)"
    "${MAVEN[@]}" -q install -DskipTests -pl semantic-graph-coverage-map -am > "$LOGS/selection.log" 2>&1
    selection="$(java -cp semantic-graph-coverage-map/target/classes \
        net.skycomposer.semanticgraph.coveragemap.AffectedTests "$PROJECT_ROOT" "$COVERAGE_MAP" <<< "$changed")"
    if grep -q '^everything' <<< "$selection"; then
        echo "Selection: everything ($(awk -F '\t' '$1 == "everything" { print $2 }' <<< "$selection"))"
        return
    fi
    full=false
    tests="$(awk -F '\t' '$1 == "it.test" { print $2 }' <<< "$selection")"
    if [[ -z "$tests" ]]; then
        library_options=(-DskipITs)
    else
        library_options=("-Dit.test=$tests" -Dfailsafe.failIfNoSpecifiedTests=false)
    fi
    [[ "$(awk -F '\t' '$1 == "demo" { print $2 }' <<< "$selection")" == true ]] || run_demo=false
    echo "Selection ($(( ($(date +%s%N) - start) / 1000000 )) ms) since ${commit:0:8}: every unit test, and"
    awk -F '\t' '$1 == "chosen" { print "  runs     " $2 } $1 == "skipped" { print "  skips    " $2 }' <<< "$selection"
    echo "  demo     $run_demo; about $(awk -F '\t' '$1 == "saved" { print $2 }' <<< "$selection") s saved against the last full run"
}

trace() {
    "${MAVEN[@]}" -q verify -DskipTests -pl .
}

verify_library() {
    # shellcheck disable=SC1091
    source scripts/testcontainers-env.sh
    "${MAVEN[@]}" clean install -Psql-gateway-composer "${library_options[@]}"
}

verify_demo() {
    # Every test of the demo, and the story of its steps in the step's log.
    if [[ "$full" == true ]]; then
        SEMANTIC_GRAPH_COVERAGE_MAP="$demo_map" semantic-graph-demo/demo.sh --no-install
    else
        semantic-graph-demo/demo.sh --no-install
    fi
}

# A full run that passed keeps its coverage map, with the commit it was recorded at.
keep_coverage_map() {
    rm -rf "$COVERAGE_MAP"
    mv "$COVERAGE_MAP.new" "$COVERAGE_MAP"
    git rev-parse HEAD > "$COVERAGE_MAP/commit"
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
rm -rf "$COVERAGE_MAP.new"
[[ "$affected" == true ]] && select_tests
run_step library verify_library
if [[ "$run_demo" == true ]]; then
    run_step demo verify_demo
else
    echo "skip   demo (no change reaches it)"
fi
if [[ "$full" == true ]]; then
    keep_coverage_map
    echo "Local CI passed; the coverage map is recorded; ci-build.yml runs the same on main the next night."
else
    echo "Local CI passed with the selected tests; the daily ci-build.yml runs every test on main the next night."
fi

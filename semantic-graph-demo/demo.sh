#!/usr/bin/env bash
# Money Trail's OS-1 demo (backlog issue demonstrate-a-client-application-generated-from-its-backlog): runs the steps of
# the story through a real SQL Gateway Composer and prints, for each step, one sentence of what it shows, in Money
# Trail's words, then its check. Each step is proven by Money Trail's own scenarios, tagged @demo-step-<n>.
#
# Usage: semantic-graph-demo/demo.sh [--no-install] [1|2|6|7|reports]...
#   no step      runs the demo's whole build (every test, the trace, the specification check) and reports every step
#   1 2 6 7      runs only the scenarios of those steps
#   reports      runs only the money flow reports (@demo-reports) and prints their rows
#   --no-install uses the library already installed in ~/.m2 (as scripts/local-ci.sh and ci-build.yml do)
# Needs: JDK 25 and Docker or podman; it builds the pinned gateway when ~/.m2 lacks it (needs git and the network).
# It reads no secret: the tests generate their own passwords.
set -euo pipefail

DEMO="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$DEMO/.." && pwd)"
readonly DEMO ROOT
readonly MAVEN=("$ROOT/mvnw" --batch-mode --no-transfer-progress)
readonly REPORTS="$DEMO/target/cucumber"
readonly LOG="$DEMO/target/demo/maven.log"

sentence() {
    case "$1" in
        1) echo "A customer opens a personal account, and a transfer moves money between two accounts once, even when it is sent again." ;;
        2) echo "The bank follows the money: SQL and Cypher name the same accounts that received money from a customer." ;;
        6) echo "Version 2 adds the beneficial owner while clerks keep opening accounts, and none is lost; clerks booking at once from one account have every transfer booked once, a stale one booked again; removing the owner name too early fails the build." ;;
        7) echo "The auditor reads who booked a transfer and when, from the fact the bank recorded." ;;
        reports) echo "The bank's analyst reads four reports of its money flows through the gateway, each proven on its seed data; a report naming a column the bank does not have fails the build." ;;
    esac
}

install=true
steps=()
for argument in "$@"; do
    case "$argument" in
        --no-install) install=false ;;
        1|2|6|7|reports) steps+=("$argument") ;;
        *) echo "Usage: $0 [--no-install] [1|2|6|7|reports]..." >&2; exit 2 ;;
    esac
done
all=false
if [[ ${#steps[@]} == 0 ]]; then
    all=true
    steps=(1 2 6 7 reports)
fi

# The Cucumber tag of a step: @demo-step-<n>, or @demo-reports for the reports.
tag() {
    if [[ "$1" == reports ]]; then echo "@demo-reports"; else echo "@demo-step-$1"; fi
}

cd "$ROOT"
mkdir -p "$(dirname "$LOG")"
: > "$LOG"
version="$(sed -n 's:.*<sql-gateway-composer.version>\(.*\)</sql-gateway-composer.version>.*:\1:p' parent/pom.xml)"
if [[ ! -f "$HOME/.m2/repository/net/skycomposer/sgc/sgc-gateway/$version/sgc-gateway-$version.jar" ]]; then
    echo "Building the pinned SQL Gateway Composer $version once..."
    scripts/build-pinned-gateway.sh >> "$LOG" 2>&1
fi
if [[ "$install" == true ]]; then
    echo "Installing the library..."
    "${MAVEN[@]}" -q install -DskipTests -Psql-gateway-composer >> "$LOG" 2>&1
fi

# shellcheck disable=SC1091
source scripts/testcontainers-env.sh
rm -rf "$REPORTS"
options=(-Psql-gateway-composer)
# A full run of scripts/local-ci.sh records the coverage map of the demo's tests (ADR-49).
if [[ -n "${SEMANTIC_GRAPH_COVERAGE_MAP:-}" ]]; then
    options+=(-Pcoverage-map "-Dsemanticgraph.coverage-map=$SEMANTIC_GRAPH_COVERAGE_MAP")
fi
if [[ "$all" == false ]]; then
    tags=""
    for step in "${steps[@]}"; do
        tags+=" or $(tag "$step")"
    done
    options+=(-Dtest=ReleasesCucumberTest -Dit.test=FollowTheMoneyCucumberIT -Dsurefire.failIfNoSpecifiedTests=false
        -Dfailsafe.failIfNoSpecifiedTests=false "-Dcucumber.filter.tags=${tags# or }")
fi
echo "Running Money Trail through the gateway (log: $LOG)..."
build=0
"${MAVEN[@]}" -f "$DEMO/pom.xml" verify "${options[@]}" >> "$LOG" 2>&1 || build=$?

# Each scenario of a step with PASSED when every one of its steps passed, from Cucumber's messages: each runner's file
# names every scenario, also those it does not run (NOTRUN there), so a scenario passes when one runner ran it and
# every runner that ran it passed it.
results() {
    local report
    for report in "$REPORTS"/*.ndjson; do
        [[ -f "$report" ]] || continue
        jq -rs --arg tag "$(tag "$1")" '
            (map(.testCase // empty) | map({key: .pickleId, value: .id}) | from_entries) as $cases
            | (map(.testCaseStarted // empty) | map({key: .testCaseId, value: .id}) | from_entries) as $started
            | (map(.testStepFinished // empty) | group_by(.testCaseStartedId)
                | map({key: .[0].testCaseStartedId, value: all(.testStepResult.status == "PASSED")})
                | from_entries) as $passed
            | map(.pickle // empty)[] | select(any(.tags[]; .name == $tag))
            | ($started[$cases[.id] // ""] // null) as $run
            | "\(if $run == null then "NOTRUN" elif $passed[$run] then "PASSED" else "FAILED" end)\t\(.name)"' \
            "$report"
    done | awk -F '\t' '
        !($2 in seen) { seen[$2] = 1; order[++n] = $2 }
        $1 == "FAILED" { failed[$2] = 1 }
        $1 == "PASSED" { passed[$2] = 1 }
        END {
            for (i = 1; i <= n; i++) {
                name = order[i]
                print (name in failed ? "FAILED" : name in passed ? "PASSED" : "NOTRUN") "\t" name
            }
        }'
}

# The rows a scenario attached (scenario.log), from the messages of the runner that ran it.
rows() {
    local report
    for report in "$REPORTS"/*.ndjson; do
        [[ -f "$report" ]] || continue
        jq -rs --arg name "$1" '
            (map(.pickle // empty) | map(select(.name == $name)) | map(.id)) as $pickles
            | (map(.testCase // empty) | map(select(.pickleId as $p | $pickles | index($p))) | map(.id)) as $cases
            | (map(.testCaseStarted // empty) | map(select(.testCaseId as $c | $cases | index($c))) | map(.id)) as $runs
            | map(.attachment // empty)[] | select(.testCaseStartedId as $r | $runs | index($r)) | .body' "$report"
    done
}

failed=0
for step in "${steps[@]}"; do
    echo
    if [[ "$step" == reports ]]; then
        echo "Reports: $(sentence "$step")"
    else
        echo "Step $step: $(sentence "$step")"
    fi
    checks="$(results "$step")"
    if [[ -z "$checks" ]]; then
        echo "  ✘ no scenario of this step ran"
        failed=1
        continue
    fi
    while IFS=$'\t' read -r status name; do
        case "$status" in
            PASSED)
                echo "  ✔ $name"
                if [[ "$step" == reports ]]; then
                    rows "$name" | sed 's/^/      /'
                fi
                ;;
            NOTRUN) echo "  ✘ $name (did not run)"; failed=1 ;;
            *) echo "  ✘ $name"; failed=1 ;;
        esac
    done <<< "$checks"
done
echo
if [[ "$build" != 0 || "$failed" != 0 ]]; then
    echo "The demo failed; the end of its log ($LOG):"
    tail -40 "$LOG"
    exit 1
fi
echo "Every step of the demo is green."

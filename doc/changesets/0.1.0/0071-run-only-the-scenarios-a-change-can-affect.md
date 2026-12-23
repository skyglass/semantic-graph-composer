# GH-71 Run Only the Scenarios a Change Can Affect

**Milestone:** OS-2

## Goal

`scripts/local-ci.sh --affected` runs only the scenarios a change can affect, instead of every scenario of each module
it touched (handoff review before merging GH-65, maintainer, 2026-12-23). In GH-63 the library step ran every gateway test class (324 s), while the classes that covered the
change took about 50 s.

## Design (confirmed by the maintainer, 2026-12-23, G1 to G7)

* **Selected by recorded coverage, not by the trace (G1):** production code's tags name design decisions and scenarios
  cover requirements, so no trace link leads from a production method to a scenario. Every full run records, per test
  class through the gateway, which library classes it ran (the JaCoCo agent, one session per test class), in the build
  directory, never committed; `--affected` maps the changed classes to those test classes (ADR-49,
  `dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1`).
* **One gateway per test JVM first (G2):** `start-the-test-gateway-once-per-test-jvm`, which every run gains from.
* **What is selected (G3):** unit tests always run; only the tests through the gateway and the demo are selected.
* **Everything when unsure (G4):** no map, a map older than the merge base with `origin/main`, a changed build file,
  test kit, a step class without a suite, or a class the map does not know runs everything; a changed step class runs
  its suite, by its glue package.
* **Skipped tests are named (G5):** the report lists every skipped class; the daily build runs everything, and a red
  daily build is fixed first; `scripts/local-ci.sh` without `--affected` runs everything.
* **The report (G6):** the time of the selection, the chosen classes, and the time saved against each class's time in
  the last full run, read from the map.

## Dependencies

* `start-the-test-gateway-once-per-test-jvm`

## Acceptance Criteria

* A change of one translator class runs every unit test and only the test classes through the gateway that the
  coverage map links to it, and the report names them and the skipped ones.
* A change of a step class runs its suite.
* No map, a stale map, a changed build file or test kit, or a class the map does not know runs everything.
* The report gives the time of the selection and the time saved against the last full run.
* A full run writes the map; the map never enters git.

## Tasks

- [x] The coverage map of a full run; the selection in `scripts/local-ci.sh`; its tests; the developer guide.
- [x] Run the scoped check; record the acceptance evidence.
- [x] The slice `start-the-test-gateway-once-per-test-jvm` (below).
- [x] Fix the daily build of 2026-12-23 (maintainer, 2026-12-23): the local deployment's job fetches the demo's build
      before `deployment/start.sh` packages it offline, and Maven's download is tried five times.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A change of one class runs every unit test and only the test classes through the gateway the map links to it, and names them and the skipped ones. | `AffectedTestsTest.aChangeOfOneTranslatorClassRunsOnlyTheTestsThatRanIt`; on this machine a one-line change of `NextStep` ran every unit test and `SchemaThroughTheGatewayCucumberIT` alone, skipped 24 test classes and the demo, and named them: about 91 s instead of about 400 s (selection 3.8 s, library 89 s). | Verified |
| A change of a step class runs its suite. | `AffectedTestsTest.aChangeOfAStepClassRunsItsSuite`; a changed scenario runs the suite of its directory (`aChangedScenarioRunsTheSuiteOfItsDirectory`). | Verified |
| No map, a stale map, a changed build file or test kit, or an unknown class runs everything. | `AffectedTestsTest.runsEverythingWhenUnsure`; the first local CI without a map printed "everything (no coverage map; this full run records one)"; `select_tests` checks the map's commit against the merge base with `origin/main`. | Verified |
| The report gives the time of the selection and the time saved. | "Selection (3788 ms) since 67a5f0aa ... about 309 s saved against the last full run". | Verified |
| A full run writes the map; the map never enters git. | The full local CI recorded 19 test classes through the gateway and 6 of the demo in `.coverage-map/`, with the commit; `.gitignore` holds it. | Verified |

## Slice: Start the Test Gateway Once per Test JVM

### Goal

The test kit starts the gateway once per test JVM and keeps it until the JVM ends, instead of once per test class: the
last lease no longer stops it (gap review of `run-only-the-scenarios-a-change-can-affect`, maintainer, 2026-12-23).
The tests through the gateway started it 9 times in one JVM, one start for every suite, about 5 s of the gateway's own
start-up each, plus its JVM and the database setup; every run pays it, full or selected, the daily build too.

### Design (confirmed by the maintainer, 2026-12-23)

* **Kept until the JVM ends:** the last lease leaves the gateway running; the next lease reuses it; a shutdown hook
  stops it when the JVM ends. Tests already isolate by data (a schema and a role of their own), not by restarts.
* **A gateway of its own where a test needs one:** the run of `GatewayOnATakenPortIT` and
  `GatewayLogsOfFailingTestsIT` keeps the old behaviour, the last lease stopping the gateway, with the system property
  `semanticgraph.gateway.stop-after-last-lease=true` of its Failsafe execution.
* **Measured:** the module's time before (4 min 50 s in the local CI of GH-67) and after, and the number of gateway
  starts of the main run (9 before), from the gateway logs.

### Dependencies

* none

### Acceptance Criteria

* A unit test shows that a second lease after the last release reuses the running gateway, that the JVM's end stops
  it, and that with `semanticgraph.gateway.stop-after-last-lease=true` the last release stops it.
* The main run of the tests through the gateway starts the gateway once; every test passes.
* The changeset records the module's time before and after.

### Tasks

- [x] The lease of `GatewayEnvironment`, its unit test, the Failsafe execution of the two tests of their own gateway.
- [x] Run the tests through the gateway; record the measurement.

### Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A second lease reuses the running gateway, the JVM's end stops it, the property restores a gateway per lease. | `GatewayLeaseTest` (2 tests) failed against a stub and passes; at the JVM's end the gateway is stopped at once, since its database may be stopping at the same time (a graceful stop then waited past Surefire's 30 s and the fork was killed). | Verified |
| The main run starts the gateway once; every test passes. | One gateway log in the main run (9 before); 78 + 3 tests pass; no gateway process is left after the run. | Verified |
| The module's time before and after. | `semantic-graph-gateway-it`: 4 min 50 s before (local CI of GH-67), 2 min 12 s and 2 min 38 s after; the library step of the local CI: 317 s before, 227 s after. | Verified |

### Trace Targets

* dsn~tests-of-a-library-on-a-deployed-gateway~1



## Trace Targets

* dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1

## Planning Audit

Overall: PASS

Sources read: `scripts/local-ci.sh`, the local CI logs of GH-67 and GH-69 (the module through the gateway 4 min 50 s;
9 gateway starts in one JVM), the trace's links (no path from production code to scenarios), `GatewayEnvironment`;
the gap review G1 to G7 (maintainer, 2026-12-23).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its test or run. | |
| trace-targets-exist | REQUIRED | PASS | ADR-49. | |
| dependencies-done | REQUIRED | PASS | The slice is done first in this pull request. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G7 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | The local check, the test kit's lease, and the daily build's fix the maintainer asked for. | |
| failure-paths-tested | FLAG | PASS | Every unsure case runs everything. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The selected tests run through the real gateway. | |

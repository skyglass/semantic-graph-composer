# GH-48 Keep the Gateway Log of Every Integration Test Class

**Milestone:** OS-1

## Goal

Make every failure of the gateway in an integration test diagnosable: each test class keeps the log of the gateway it
started, and a gateway that fails to start shows why in the test's failure (review of the plan before merging GH-44, maintainer, 2026-12-19). During GH-44 the gateway exited at
startup once for `SchemaThroughTheGatewayCucumberIT`, and the cause was lost because every class writes the same
`target/semantic-graph-gateway/gateway.log`.

## Design

* `GatewayEnvironment` writes the log of each gateway start to `gateway-<n>-<first class>.log`: one gateway serves
  every test class of a run, so the log belongs to the start, not to a class. `acquire(jar, owner)` names the owner, and
  `acquire(jar)` finds its caller; each lease remembers the log of its gateway, which a failing test names (G1 of the
  gap review before merging GH-46, maintainer, 2026-12-20).
* A gateway that ends before it is ready because its port was taken meanwhile (`freePort()` picks a port the gateway
  binds only later) is started once more on new ports, and the log says so (G2, unproven until the log shows it).
* `awaitReady` becomes package-private, the seam of the unit test of the failure path (G3).
* When the gateway ends before it is ready, the `IllegalStateException` carries its last 40 log lines and the path of
  the whole log.
* No change to the gateway itself.

## Dependencies

* none

## Acceptance Criteria

* After a run of `semantic-graph-gateway-it`, every gateway start has its own log file, and a failing test names the
  log of the gateway it used.
* A gateway that ends before it is ready on a port taken meanwhile is started once more on new ports, and its log says
  so.
* A gateway that exits before it is ready fails the test with its last log lines and the log's path (a unit test with a
  process that exits at once).

## Tasks

- [x] Change `GatewayEnvironment`; write its test.
- [x] Slow end-to-end tests of the retry on a taken port and of the log a failing test names, each against a gateway of
  its own, in a failsafe execution of their own (maintainer, 2026-12-20).
- [x] Run `scripts/local-ci.sh --affected`; record the acceptance evidence.

## Trace Targets

* dsn~tests-of-a-library-on-a-deployed-gateway~1

## Planning Audit

Overall: PASS

Sources read: `GatewayEnvironment` (acquire, release, start, awaitReady, gatewayLog), the gateway integration test
runners, ADR on tests of a library on a deployed gateway, the gap review before merging GH-46 (G1-G3, maintainer,
2026-12-20).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion is proven by a test of `GatewayEnvironment` or a run of the module. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~tests-of-a-library-on-a-deployed-gateway~1` exists. | |
| dependencies-done | REQUIRED | PASS | None. | |
| open-questions-resolved | REQUIRED | PASS | G1-G3 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | Only the test kit; the gateway is not changed. | |
| failure-paths-tested | FLAG | PASS | A process that exits at once; a taken port. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | Tests keep running through the real gateway. | |

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Every gateway start has its own log file, and a failing test names the log of the gateway it used. | A run of `semantic-graph-gateway-it` left `gateway-1-AnalyticalSqlThroughTheGatewayIT.log` to `gateway-9-ModelVersionSwitchSteps.log`; `GatewayLogsOfFailingTestsIT`: a failing `@SemanticGraphTest` names `gateway-<n>-FailingClientFixture.log` (suppressed exception), a failed scenario names `gateway-<n>-FailingScenarioSteps.log` in its report, each file exists and is not empty. | Verified |
| A gateway that ends before it is ready on a taken port is started once more on new ports, and its log says so. | `GatewayOnATakenPortIT`: the real gateway logged "Port … was already in use", the log says "starts the gateway again on new ports", and a query through it answers; `GatewayEnvironmentTest.tellsAGatewayThatEndedOnATakenPort`. | Verified |
| A gateway that exits before it is ready fails with its last log lines and the log's path. | `GatewayEnvironmentTest.failsAGatewayThatEndsBeforeItIsReadyWithItsLastLogLinesAndItsLog` (last 40 of 50 lines, the path). | Verified |

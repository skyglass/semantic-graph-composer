# GH-101 Create the Property Graph through the Gateway

**Milestone:** OS-2

## Goal

Create and query the property graph of the semantic model in Apache AGE through the gateway, and refuse a database
without AGE with an error that says how to load it. Creating the graph through the gateway and returning Java values
from graph queries already work (`SemanticGraphTemplate`, RI-6); this issue adds the readiness check (pre-merge
check of PR #100, maintainer, 2026-12-27).

## Design (proposed, to be confirmed with the maintainer)

* `SemanticGraphTemplate.createGraphSchema` applies the AGE statements; `queryGraph` returns `agtype` values converted to Java values.
* The database loads AGE (`shared_preload_libraries` or `session_preload_libraries`); the user guide says how, and a readiness check says when it is missing.
* **Settled (maintainer, 2026-12-27): each database projects its own graph** (ADR-18): graph writes never pass
  through the transaction log; for an exclusive schema the log is the only record and every database, its graph
  included, a view rebuilt from it.
* **Graph queries through `sgc-jdbc` wait for the gateway:** once it binds untyped parameters (OI-13 a), they run through
  `sgc-jdbc` and its contract test is turned around; until then they use the gateway's PostgreSQL port. This is a
  note, not a criterion of this issue.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

Money Trail creates its property graph through the gateway at start, one label per concept; started on a database
without AGE, it stops with the error that says how to load it.

## Acceptance Criteria

* The scenarios of `graph-schema-translator` pass against the gateway.
* A database without AGE refuses `createGraphSchema` with an `E-SGR-SPR` error whose mitigation says how to load it
  (`shared_preload_libraries` or `session_preload_libraries`), and no statement of the graph is left half applied.

## Tasks

- [x] Write the readiness check, its error, and the tests; a scenario on a database without AGE.
- [x] Record ADR-18's evidence; run `./mvnw verify`; record the acceptance evidence.

## Implementation Notes

* `SemanticGraphTemplate.createGraphSchema` turns the SQL states of a database without AGE (`3F000`, no schema
  `ag_catalog`; `42883`, no function of it; `58P01`, no library file) into `E-SGR-SPR-32` (`FIX_DEPLOYMENT`), whose
  mitigation says how to install, create, and load AGE; the first statement fails, so nothing of the graph is applied.
* `GatewayEnvironment.administrator(String)` reaches another database of the same server, which the scenario creates
  without AGE and drops afterwards.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The scenarios of `graph-schema-translator` pass against the gateway. | `GraphSchemaCreatorCucumberIT` "Create the property graph through the gateway twice and change nothing the second time"; `GeneratedStatementsThroughTheGatewayIT` (6). | Verified |
| A database without AGE refuses `createGraphSchema` with an `E-SGR-SPR` error saying how to load it, nothing half applied. | Scenario "Refuse to create the property graph on a database without Apache AGE" on a real database without AGE. | Verified |

## Trace Targets

* req~translate-the-semantic-model-into-a-property-graph~1
* dsn~property-graph-is-a-projection-of-the-relational-state~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-18, `SemanticGraphTemplate` and `AgeQueryTranslator`, the demo's configuration, the
open issues OI-13 a and b, the gateway's handoff of its PR #116 (an exclusive schema's log is its only record), the
pre-merge check of PR #100 (2026-12-27).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its scenarios. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-18 exist. | |
| dependencies-done | REQUIRED | PASS | `prove-the-generated-statements-through-a-real-gateway` is done. | |
| open-questions-resolved | REQUIRED | PASS | OI-2 settled: each database projects its graph; the `sgc-jdbc` criterion waits for the gateway as a note. | |
| scope-stays-in-bounds | FLAG | PASS | Only the readiness check; the rest already works. | |
| failure-paths-tested | FLAG | PASS | A database without AGE has its scenario. | |
| one-semantic-model-for-every-store | FLAG | PASS | The graph is translated from the one model. | |
| through-the-gateway | FLAG | PASS | The graph is created through the gateway; its writes stay out of the log by ADR-18. | |

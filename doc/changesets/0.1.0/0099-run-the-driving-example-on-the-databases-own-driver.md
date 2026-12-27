# GH-99 Run the Driving Example on the Database's Own Driver

**Milestone:** OS-2

## Goal

Prove that the driving example runs unchanged on PostgreSQL's own driver straight to the database, as it does through
the gateway, with the same results except the asynchronous writes (split from
`find-and-choose-the-sql-generation-of-the-database-as-a-plugin`, G4, maintainer, 2026-12-25; moved there from
`switch-between-the-gateway-and-the-databases-own-driver-by-the-jdbc-url`, D3).

## Design (proposed, to be confirmed with the maintainer)

* **One switch in the example:** `MoneyTrailConfiguration` passes `semantic-graph.connection` to
  `SemanticGraphRepositories.connection(...)` (ADR-53), so the example's code is the same on both connections.
* **A second data source in its tests:** a plain PostgreSQL container, with the same migrations, instead of the test
  gateway, chosen by a system property of the run.
* **What runs there:** every scenario and test of the example except those of the gateway's own behaviour, tagged
  `@gateway-only` (pre-merge check of PR #98, maintainer, 2026-12-25; three more found by the first run, GH-99): the resent transfer taken once (`scn~transfer-money.takes-a-resent-transfer-once~1`,
  `scn~serve-money-trail-over-http.books-a-resent-transfer-once~1`), the stale booking refused when the gateway
  applies it (`scn~transfer-money.books-again-a-transfer-refused-as-stale~1`), the transfer of release 1 refused for
  its missing version, which only asynchronous writes need (`scn~serve-money-trail-over-http.refuses-a-transfer-at-release-one~1`,
  `scn~use-money-trail-in-the-browser.shows-the-reason-of-a-refused-transfer~1`), the late booking past its deadline
  (`MoneyTrailLateBookingIT`), the conflicting asynchronous booking (`MoneyTrailConflictingBookingIT`), and the
  booking on an account kept as a tombstone (`MoneyTrailClosedAccountIT`). On the
  database the stale booking is refused at the save instead (`E-SGR-SPR-2`), proven by a scenario of its own modelled
  on the library's "Refuse saving an aggregate that another instance changed", which already runs on both connections.
* **The setup of #95, not a new one:** the second data source is `TestSchema.databaseDataSource()`, chosen by the
  system property `semantic-graph.it.connection=database` (GH-95). The example's migrations, with the library's
  version guards, apply unchanged on the plain database.
* **Only in the daily build:** a step of `daily-ci.yml` runs the example's tests with
  `semantic-graph.it.connection=database`; `scripts/local-ci.sh --affected` stays as short as it is.
* **Not the contract kit:** the kit of ADR-32 tests the gateway's own contract, which a plain database does not have.

## Dependencies

* `find-and-choose-the-sql-generation-of-the-database-as-a-plugin`

## Acceptance Criteria

* The daily build runs the example's scenarios on PostgreSQL's own driver, with the same results as through the
  gateway, except the scenarios tagged `@gateway-only`.
* The eight cases of the gateway's own behaviour are tagged `gateway-only` and run only through the gateway.
* On the database, a stale booking is refused at the save with `E-SGR-SPR-2`, and the start warns once with
  `W-SGR-SPR-1` naming the example's aggregates with asynchronous writes.
* The example's code and configuration differ between the two runs only in the JDBC URL.

## Tasks

- [x] Specify the tags and the scenario of the stale booking on the database.
- [x] Add the run with `semantic-graph.it.connection=database` to `daily-ci.yml`.
- [x] Record the acceptance evidence.

## Implementation Notes

* `MoneyTrailConfiguration` passes `semantic-graph.connection` to `SemanticGraphRepositories.connection`, and `Bank`
  awaits a gateway outcome only on the gateway: on the database a commit applied the write (ADR-53).
* The tests choose the connection by `semantic-graph.it.connection` (`MoneyTrailConnection`), with
  `TestSchema.databaseDataSource()` and the new `TestSchema.databaseUrl()` for the service.
* `FollowTheMoneyOnTheDatabaseCucumberIT` runs the scenarios without `@gateway-only`, and
  `FollowTheMoneyCucumberIT` those without `@database-only`, so no run reports a skipped scenario; the demo's
  failsafe configuration leaves the database suite out, and the step "Run Money Trail on PostgreSQL's own driver" of
  `ci-build.yml`, which `daily-ci.yml` starts, names it. The gateway-only JUnit tests are tagged and disabled by the
  property, so the daily run reports them as skipped.
* The first run on the database found three more cases of the gateway's own behaviour (the two refusals of release 1,
  the tombstone), and a clerk of the tests that books again only after a refusal at the apply: `Clerk` books again
  after `E-SGR-SPR-2` at the save too.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The daily build runs the example's scenarios on PostgreSQL's own driver, with the same results except the gateway-only cases. | `FollowTheMoneyOnTheDatabaseCucumberIT` 26 scenarios and the JUnit tests (9, 3 gateway-only skipped) green locally on the database; the step in `ci-build.yml`. | Verified locally; daily run pending |
| The eight gateway-only cases run only through the gateway. | `demo.sh --no-install`: 39 tests, none skipped, every demo step green. | Verified |
| On the database a stale booking is refused at the save with `E-SGR-SPR-2`, and the start warns once with `W-SGR-SPR-1`. | Scenario "Refuse a stale booking at its save on the database's own driver". | Verified |
| Code and configuration differ only in the JDBC URL. | `MoneyTrailServiceSteps` starts the same service with another `spring.datasource.url` only; `MoneyTrailConfiguration` tells the connection itself. | Verified |

## Trace Targets

* dsn~the-databases-own-driver-as-a-second-connection~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-53, the scenarios of `aggregate-repository` tagged `@both-connections`, the
example's specification and its integration tests (`MoneyTrailLateBookingIT`, `MoneyTrailConflictingBookingIT`), its
migrations V1 to V3, `TestSchema.databaseDataSource()`, the pre-merge check of PR #98 (2026-12-25).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its tag, scenario, or build step. | |
| trace-targets-exist | REQUIRED | PASS | ADR-53 exists. | |
| dependencies-done | REQUIRED | PASS | `find-and-choose-the-sql-generation-of-the-database-as-a-plugin` is done (GH-97). | |
| open-questions-resolved | REQUIRED | PASS | The five gateway-only cases and the setup are named (R1 to R4). | |
| scope-stays-in-bounds | FLAG | PASS | The example only; the contract kit stays with the gateway. | |
| failure-paths-tested | FLAG | PASS | The stale booking on the database has its own scenario. | |
| one-semantic-model-for-every-store | FLAG | PASS | The same model and migrations on both connections. | |
| through-the-gateway | FLAG | PASS | The gateway stays the recommended connection; the direct run is daily only. | |

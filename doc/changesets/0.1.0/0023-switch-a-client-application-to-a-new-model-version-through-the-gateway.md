# GH-23 Switch a Client Application to a New Model Version through the Gateway

**Milestone:** OS-1

## Goal

Move a running client application to any new version of its semantic model through SQL Gateway Composer without a pause and without losing or doubling a write: the new client applies its migration at startup while the previous version keeps writing, breaking versions included, because the build already made sure that no deployed client still uses what a version removes (maintainer, 2026-12-16).

## Design (confirmed in the gap review, maintainer, 2026-12-17)

* **G1, releases:** "two versions ahead" counts releases, the Flyway versions of `semantic_graph_schema_history`.
  `SemanticGraphMigrations` refuses a database two or more releases ahead before it migrates, with `E-SGR-SPR-6` naming
  both releases; Flyway alone ignores future migrations.
* **G2, the breaking switch:** proven in `semantic-graph-gateway-it` with test releases (release 2 deprecates
  `Subscriber.nickname`, release 3 removes it); Money Trail's demo slice is its compatible switch from release 1 to 2.
* **G3, the previous client:** it writes with the statements of its release's model, beside the new client's migration
  and writes, with unique identities and resends under the same key; the counts are exact.
* **G4, buffered writes and DDL (OI-6):** proven through the gateway by G3's test.
* **G5, clients that start together:** a scenario; Flyway's lock holds through the gateway.
* **G6, load:** two writers of the previous release, 200 writes each, one asynchronous (every tenth resent), one
  synchronous, across the migration.
* **G7, rollback by one release:** a client of release 1 asks Money Trail's question on the database of release 2; no
  down-migrations.
* **G8, ADR-24:** `draft`, `Needs: impl, utest, itest`.
* **G9, found while implementing (maintainer, 2026-12-17):** a release's statements left the deprecated column in, so
  the next release's drop would have broken the previous release's writes. The statements now leave out every
  attribute deprecated for removal that the release's uses file says its client no longer uses (`ReleaseUses`); one
  it still uses stays, and GH-17 refuses its removal.

## Design (as first proposed)

* ADR-24: every version switches the same way, with no pause and no drain; the client's responsibility is to fix its deprecations before the next version, and the build fails otherwise (ADR-23).
* Flyway is run by the client's Spring Boot application at startup, never by the library or a separate job (maintainer, 2026-12-16).
* A client starts against a database of its own version or the next one, and refuses one two or more versions ahead (maintainer, 2026-12-16).
* Idempotency keys make a write retried during the rollout take effect once.
* To prove with the reference project: the gateway applies a client's buffered asynchronous writes and the DDL of a migration in the order of its transaction log (OI-6).
* **Security:** none beyond the data source's own login.

## Dependencies

* `generate-the-migration-from-the-change-of-the-semantic-model`
* `refuse-removing-a-deprecated-element-the-client-still-uses`
* `write-aggregates-asynchronously-with-idempotency-keys`

## Demo Slice (the driving example)

The demo's client moves to a new model version while it keeps writing. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `model-version-switcher` pass against the gateway.
* Under load, through a breaking version, no write is lost and none takes effect twice.
* The previous client's acceptance scenarios pass against the new database version, and a rollback by one version passes them too (ADR-32).
* A release's statements name no attribute deprecated for removal that its client no longer uses (G9).

## Tasks

- [x] Answer OI-6 from the reference project.
- [x] Write the startup version check and its tests.
- [x] Write the switch test under load against a real gateway.
- [x] Promote ADR-24 to `draft`.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
* dsn~every-model-version-switches-without-a-pause~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, ADR-23, ADR-24, `open_issues.md` (OI-6), `resolved_issues.md`, the requirement and
`model-version-switcher`, `SemanticGraphMigrations`, `AggregateStatementTranslator`, the reference project's
documents on Flyway and asynchronous writes, the handoff of SQL Gateway Composer of 2026-12-17.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has a scenario or a test | |
| trace-targets-exist | REQUIRED | PASS | the requirement and ADR-24 exist | |
| dependencies-done | REQUIRED | PASS | GH-15, GH-17, GH-19 | |
| open-questions-resolved | REQUIRED | PASS | G1-G9 confirmed; OI-6 proven | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | two releases ahead refused | |
| one-semantic-model-for-every-store | FLAG | PASS | | |
| through-the-gateway | FLAG | PASS | every test through a real gateway | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `model-version-switcher` pass against the gateway. | `ModelVersionSwitchThroughTheGatewayCucumberIT`: roll out a release while the previous one keeps writing (11 s), refuse a database two releases ahead (`E-SGR-SPR-6`), migrate once when two clients start together. | Verified |
| Under load, through a breaking version, no write is lost and none takes effect twice. | The first scenario: release 3 drops `nickname` while release 2 writes 200 asynchronous (20 resent, each answered `W-SGC-96` "already") and 200 synchronous; exactly 200 and 200 rows, plus 20 and 20 of release 3. | Verified |
| The previous client's acceptance scenarios pass against the new database version, and a rollback by one version passes them too. | `MoneyTrailReleaseSwitchIT`: release 1 writes 200 accounts and 200 customers while release 2 migrates, all stored, and the booking of release 2 applies; a client of release 1 answers `follow-the-money`'s question in SQL and Cypher on release 2's database. | Verified |
| A release's statements name no attribute deprecated for removal that its client no longer uses. | `AggregateStatementTranslatorTest.namesNoDeprecatedAttributeTheClientNoLongerUsesAndKeepsTheOthers`, `ReleaseUsesTest`. | Verified |

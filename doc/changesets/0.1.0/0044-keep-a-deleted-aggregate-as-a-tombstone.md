# GH-44 Keep a Deleted Aggregate as a Tombstone

**Milestone:** OS-1

## Goal

Refuse, not only report, an asynchronous save of an aggregate another instance deleted meanwhile: a delete keeps the
aggregate's row as a tombstone at its next version, so the version guard (ADR-36) refuses every later update of it and
the gateway applies none of that transaction (gap review before merging GH-38, maintainer, 2026-12-18: "confirm all").

## Design

* A delete of an aggregate with asynchronous writes sets its next version and marks the row deleted instead of removing
  it; its relationships and owned entities are removed as today.
* The version guard refuses an update of a deleted row with its own SQLSTATE, `SGR07`, not the stale save's `SGR06`,
  since `SHOW GATEWAY OUTCOME` answers only the SQLSTATE; the outcome maps it to a new `E-SGR-SPR` code whose mitigation
  says the aggregate was deleted and must not be saved again, so a booking on a deleted account becomes a dead letter,
  whole (plan review before merging GH-40, maintainer, 2026-12-19: "confirm all").
* **The guard checks the mark first (D1).** A stale update writes the loaded version plus one, which is the tombstone's
  version, so without it the guard would answer `SGR06` (stale). It raises `SGR07` for a deleted row, mapped to
  `E-SGR-SPR-19`; a guard without `SGR07` is replaced in place, as GH-40 did for `SGR06`.
* **The mark (D2).** A column `deleted_at TIMESTAMP NULL` (null: live), added by the generated migration as a
  compatible change. The delete of an aggregate with asynchronous writes is one guarded `UPDATE` that writes its next
  version and `deleted_at`; it records its closing event and removes links and owned entities as today. Synchronous
  aggregates keep deleting the row.
* **A deleted identity is not used again (D3, option A).** An insert of the identity of a tombstone is refused with
  `SGR07` (`E-SGR-SPR-19`) by a `BEFORE INSERT` check of the guard; the mitigation says to choose a new identity.
* **Tombstones only after the release switch (D4, option A).** Instances of the earlier release do not know the mark
  and would read a tombstone as live; deletes write tombstones only once the release switch (ADR-24) says no earlier
  instance runs, and remove the row until then.
* **Reads (D5, D6 option A).** `findById`, semantic queries, and the graph projection leave a deleted aggregate out as
  what a query asks for, but follow references into it, so history stays whole (a trail through a deleted counterparty).
  `NativeQueryCheck` reports a native query that reads a table with tombstones without `deleted_at IS NULL`.
* The generated migration adds the mark; removing tombstones after a retention period is a later question.
* **Security (D7):** a delete clears every nullable attribute column of the tombstone and keeps the identity, the
  version, and `NOT NULL` values; the guide names this limit, and erasing the rest is a later question.
* Decided (gap review before merging GH-42, maintainer, 2026-12-19: "confirm all").

## Dependencies

* `refuse-a-save-that-changes-no-row`

## Demo Slice (the driving example)

A Money Trail booking on an account another instance deleted is refused with the deleted aggregate's code, not `E-SGR-SPR-7`, and no money moves.

## Acceptance Criteria

* A save of an aggregate deleted meanwhile is refused at apply, and nothing of its transaction is applied; its outcome
  is refused with a new `E-SGR-SPR` code for a deleted aggregate (guard SQLSTATE `SGR07`), never `E-SGR-SPR-7`, listed in
  the guide's error table (plan review before merging GH-40, maintainer, 2026-12-19: "confirm all").
* The guard raises `SGR07` for an update of a deleted row before it checks the version, so the outcome is
  `E-SGR-SPR-19`, never `E-SGR-SPR-7`; an existing guard without `SGR07` is replaced in place (D1).
* An asynchronous delete is one guarded `UPDATE` of the next version and `deleted_at`, with its closing event; links
  and owned entities are removed; a synchronous delete still removes the row (D2).
* An insert of a deleted aggregate's identity is refused with `E-SGR-SPR-19`, whose mitigation says to choose a new
  identity (D3).
* Deletes write tombstones only after the release switch says no instance of the earlier release runs; before it, they
  remove the row (D4).
* A deleted aggregate is found by no `findById` and by no semantic query or graph query as what it asks for, but a
  query that follows a reference into it still finds the referencing rows (D6); `NativeQueryCheck` reports a native
  query on a table with tombstones without `deleted_at IS NULL` (D5).
* A delete clears the tombstone's nullable attribute columns; the guide names what stays (D7).
* The generated migration adds the mark to every table of an aggregate with asynchronous writes, without a pause.

## Tasks

- [x] Scenarios red first; the delete, the guard and its insert check, the reads, the native query check, the migration.
- [x] The release switch condition for tombstones; ADR-36 and the guide (`E-SGR-SPR-19`, the limit of D7).
- [x] Run `scripts/local-ci.sh --affected`; record the acceptance evidence.

## Found during the implementation

* **Schema generation 3 (maintainer, 2026-12-19: "confirm all").** The mark is a new schema generation (ADR-39), so a
  released migration stays as released and the next one adds `deleted_at`; Money Trail's pending release 2
  (`model-1.1.json`, `V2__semantic_graph_1_1.sql`) was written again at generation 3.
* **The release switch condition (D4 option A, maintainer, 2026-12-19: "confirm all").** The repositories read the
  generation of the release before the client's from the released model files on the class path; deletes leave
  tombstones when it is 3 or more, or when no earlier release is there, and `tombstones(boolean)` lets an operator turn
  them on once the rollout has finished. Money Trail's demo slice uses the switch, since its release 1 is generation 1.
* **No graph change (D6).** The library writes no graph vertices yet, so leaving tombstones out of the graph
  projection belongs to `keep-the-graph-in-step-with-committed-aggregates`.
* **The native query check follows references (D5 with D6, maintainer, 2026-12-19: "confirm").** A table joined only
  on its identity, following another table's reference, needs no `deleted_at` condition, so a report keeps the money a
  closed account sent and received; every other read of a table with tombstones must name `deleted_at`
  (`E-SGR-SQL-8`). The guard's own refusal is `E-SGR-SQL-7`.
* **A new aggregate with a deleted identity in its own transaction** sends the key of the deleted aggregate's first
  save, so the gateway's check of a used key (`E-SGR-SPR-12`) should refuse it before the guard does; not measured. The
  scenario proves the guard's insert check in a transaction whose key is another aggregate's.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A save of an aggregate deleted meanwhile is refused at apply, nothing of its transaction applied, with `E-SGR-SPR-19`, listed in the guide. | Scenario `keeps-a-deleted-aggregate-as-a-tombstone` (payment and wallet, neither applied); `answersAWriteOfADeletedAggregateAsRefusedWithItsOwnCode`; guide row `E-SGR-SPR-19`, `UserGuideSnippetsTest`. | Verified |
| The guard raises `SGR07` before the version check; a guard without it is replaced (D1). | `keepsADeletedAggregateAsATombstoneFromTheThirdSchemaGeneration`, `guardsTheVersionOf...` (replacement by `SGR07`); the scenario above answers `E-SGR-SPR-19`, not `-7`. | Verified |
| An asynchronous delete is one guarded `UPDATE` of the next version and `deleted_at`; a synchronous delete removes the row (D2). | The tombstone statement in `AggregateStatementTranslatorTest`; the scenario's tombstone at version 2; `deletes-an-aggregate` (synchronous customer). | Verified |
| An insert of a deleted identity is refused with `E-SGR-SPR-19` (D3). | Scenario `refuses-a-new-aggregate-with-the-identity-of-a-deleted-one`. | Verified |
| Tombstones only after the release switch; before it, deletes remove the row (D4). | `TombstoneRuleTest`; scenario `reports-a-save-that-changed-no-row` with tombstones off; `MoneyTrailClosedAccountIT` with `tombstones(true)`. | Verified |
| No `findById` or semantic query finds a tombstone as what it asks for; references into it are followed (D6); `NativeQueryCheck` reports a read without `deleted_at IS NULL` (D5). | `TombstonesInQueriesTest`; the scenarios' `findById`; `reportsAQueryOfATableWithTombstonesThatDoesNotLeaveThemOut`; Money Trail's reports. | Verified |
| A delete clears the tombstone's nullable attributes; the guide names what stays (D7). | The scenario's tombstone without its balance; guide section 2. | Verified |
| The generated migration adds the mark without a pause. | `marksTheTableOfAnAggregateWithAsynchronousWritesForTombstonesFromTheThirdGeneration`; `keepsAMigrationOfAnEarlierSchemaGeneration...`; Money Trail's V2. | Verified |

## Trace Targets

* req~persist-aggregates-through-the-gateway~1
* dsn~stale-asynchronous-saves-refused-at-apply~1

## Planning Audit

Overall: PASS

Sources read: this issue; GH-40 and GH-42 changesets; ADR-24, ADR-35, ADR-36; `AggregateStatementTranslator` (the guard
and the delete), `SemanticGraphRepository.delete`, `NativeQueryCheck`. Gap review before merging GH-42 (gap review before merging GH-42, maintainer, 2026-12-19: "confirm all"): D1 to D7.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion proves `req~persist-aggregates-through-the-gateway~1` or `dsn~stale-asynchronous-saves-refused-at-apply~1`. | |
| trace-targets-exist | REQUIRED | PASS | Both exist. | |
| dependencies-done | REQUIRED | PASS | GH-40 (outcome reading) and GH-42 (retry keys) are done. | |
| open-questions-resolved | REQUIRED | PASS | Revive or refuse (D3), rollout readers (D4), references (D6) decided. | |
| scope-stays-in-bounds | FLAG | PASS | Removing old tombstones and full erasure stay later questions. | |
| failure-paths-tested | FLAG | PASS | Stale update, delete, insert of a deleted identity, earlier-release reader. | |
| one-semantic-model-for-every-store | FLAG | PASS | The mark is generated for SQL and left out of the graph projection. | |
| through-the-gateway | FLAG | PASS | Scenarios run through the real gateway. | |

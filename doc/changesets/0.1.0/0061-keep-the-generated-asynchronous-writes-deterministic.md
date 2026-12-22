# GH-61 Keep the Generated Asynchronous Writes Deterministic

**Milestone:** OS-2

## Goal

Let every asynchronous write the library generates be the same transaction when it is resent: no value the database
chooses at apply time (`now()`, `random()`, `gen_random_uuid()`, `clock_timestamp()`, an identity), because
SQL Gateway Composer will pin such values at intake and refuse the ones it cannot pin (maintainer, 2026-12-22).
* **What the gateway does (reference project, read 2026-12-22):** the pinned gateway passes an asynchronous write's
  text through, so the database evaluates `now()` when it applies it, and again on every replay. SQL Gateway
  Composer pins `now()`, `random()`, `gen_random_uuid()`, and `nextval()` at intake, and refuses
  `clock_timestamp()` and per-row values, only for its exclusive replicable virtual schemas, from its transaction log
  on; the applier never chooses them. The library binds the application's time anyway: it holds in every kind of
  schema and gateway version, and it is the business operation's time.

## Design (proposed, to be confirmed with the maintainer)

* The library's soft delete writes `deleted_at = now()` (`AggregateStatementTranslator`); it binds the deletion time
  instead, chosen once per business operation, as ADR-35 asks of an event's time (maintainer, 2026-12-22, D1):
  * from the closing event's `@RecordedAt`, which the event rows already use;
  * for an aggregate without events, from the caller: `delete(aggregate, at)`;
  * an asynchronous deletion with neither is refused with a new `E-SGR-SPR` error and its mitigation; the library
    never reads the clock itself, since a resend after a lost answer would then send another time under the same
    idempotency key, which the gateway refuses (`E-SGC-131`).
* Synchronous deletions bind the time the same way, so one statement form serves both write modes (D3).
* A build test checks every statement the PostgreSQL module generates for an asynchronous aggregate: no
  non-deterministic function (`now()`, `current_timestamp`, `clock_timestamp()`, `random()`,
  `gen_random_uuid()`, `nextval`), every insert lists every column, and a migration gives only constant defaults to
  the columns of asynchronous aggregates (D2).
* `deleted_at` becomes the application's time instead of the database's; the reports read it, so the user guide says
  to keep the application's instances in time sync (D4).
* **Security:** none.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys` (done)

## Acceptance Criteria

* Deleting an aggregate binds its deletion time from its closing event or from the caller; a resend of the deletion is
  the same transaction, and the gateway takes it once.
* An asynchronous deletion without a time is refused with its error and mitigation, before anything is sent.
* The build fails when a generated asynchronous write calls a non-deterministic function, leaves a column out of an
  insert, or relies on a non-constant default.
* The user guide says whose clock sets `deleted_at`.

## Tasks

- [x] Scenarios first (the resent deletion, the refused deletion without a time); bind the deletion time; the build test; the user guide's note on times.
- [x] Added on this pull request (maintainer, 2026-12-22): Money Trail's Clean up data and Rebuild data buttons behind a
  toggle (demo backlog `010-clean-up-and-rebuild-the-demo-data`), the People dashboard in
  `demonstrate-the-semantic-graph-on-a-people-ontology`, and the new issue
  `create-the-version-guard-in-the-generated-migration`.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Deleting an aggregate binds its deletion time from its closing event or from the caller; a resend of the deletion is the same transaction, and the gateway takes it once. | `SemanticGraphRepository.delete(aggregate)` takes the last registered event's `@RecordedAt`, `delete(aggregate, at)` the caller's time; the tombstone statement binds `"deleted_at" = ?` (`AggregateStatementTranslatorTest`). Scenario `aggregate-repository-takes-a-resent-deletion-once` through the gateway: the resend is answered from the write log (`W-SGC-96`, "already") under `Wallet:w-1:2`, and the tombstone keeps version 2 and the chosen time. `MoneyTrailClosedAccountIT` closes with the clerk's time. | Verified |
| An asynchronous deletion without a time is refused with its error and mitigation, before anything is sent. | Scenario `aggregate-repository-refuses-an-asynchronous-deletion-without-a-time`: `E-SGR-SPR-23` naming the aggregate, its identity, `delete(aggregate, at)`, and `@RecordedAt`; no statement reached the gateway; the wallet still holds 100 at version 1. | Verified |
| The build fails when a generated asynchronous write calls a non-deterministic function, leaves a column out of an insert, or relies on a non-constant default. | `DeterministicAsynchronousWritesTest` (3 tests) over every write, guard, event, link, schema, and schema change of an asynchronous aggregate with tombstones. | Verified |
| The user guide says whose clock sets `deleted_at`. | `doc/user-guide/aggregate-repository.md`, "A deletion has the application's time", and the row of `E-SGR-SPR-23` (`UserGuideSnippetsTest`). | Verified |

## Trace Targets

* dsn~idempotency-keys-from-the-aggregates-identity-and-version~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-35, `AggregateStatementTranslator` (the soft delete's `now()`, the event rows'
bound `recorded_at`), `SemanticGraphRepository` (`@RecordedAt`, the closing event), `RelationalSchemaTranslator`
(the constant version default), SQL Gateway Composer's handoff of PR #105, the gap review of the pre-merge check of
PR #60 (maintainer, 2026-12-22, "confirm all").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario or the build test. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~idempotency-keys-from-the-aggregates-identity-and-version~1` exists. | |
| dependencies-done | REQUIRED | PASS | Asynchronous writes with idempotency keys are done. | |
| open-questions-resolved | REQUIRED | PASS | D1 to D4 confirmed; which functions the gateway will refuse is asked (Q-semantic-graph-composer-58-1) but does not block: the library calls none. | |
| scope-stays-in-bounds | FLAG | PASS | The PostgreSQL module and the repository's deletion only. | |
| failure-paths-tested | FLAG | PASS | A resent deletion, a deletion without a time. | |
| one-semantic-model-for-every-store | FLAG | PASS | No model change. | |
| through-the-gateway | FLAG | PASS | The resend scenario runs through the test gateway. | |

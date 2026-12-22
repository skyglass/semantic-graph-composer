# GH-63 Create the Version Guard in the Generated Migration

**Milestone:** OS-2

## Goal

The version guard of an aggregate with asynchronous writes (ADR-36) is part of the schema the developer reviews and
Flyway records, as the append-only trigger already is (ADR-43), instead of DDL the application sends when it starts
(maintainer, 2026-12-22, "confirm all").

## Design (proposed, to be confirmed with the maintainer)

* **Why (review of the plan, 2026-12-22):** `SemanticGraphRepositories.guardVersions()` creates the function
  `semantic_graph_version_guard_1` and the triggers `<table>_version_guard` and `<table>_insert_guard` at startup.
  * Two ways to create the schema: the append-only trigger (`SGR08`) is in the migration, the version guard is not,
    so a reviewer of `V<n>__semantic_graph_<major>_<minor>.sql` does not see the logic that refuses writes.
  * With a separate migration login (`spring.flyway.user`), the application's login still needs to create functions
    and triggers on tables it does not own, which the separate login exists to avoid.
  * The DDL is outside `flyway_schema_history`, and a schema is unguarded between its migration and the first start.
* **The migration creates it:** the migration that gives an aggregate with asynchronous writes its version column, or
  its `deleted_at` (generation 3), creates the guard function and the triggers; a new such aggregate's `CREATE TABLE`
  gets them in the same migration.
* **The guard is a schema generation (N1, maintainer, 2026-12-22):** the guard in the migration is schema generation 4
  (ADR-39), and a changed guard body is the next generation; the plugin's `migration` goal writes a migration whenever
  the current generation is newer than the last released one, also without a model change, so a library upgrade that
  changes the guard reaches every schema through Flyway.
* **An earlier release beside the migration (N2, maintainer, 2026-12-22):** an instance of the earlier library that
  starts after the migration still runs its startup DDL; it must leave the migration's guard in place: its `DO` block
  creates its own function only when missing and never re-points an existing trigger, which a test proves by starting
  the earlier release after the migration.
* **A changed guard is a new migration:** a change of the guard's body is a new function version
  (`semantic_graph_version_guard_2`) that the plugin's `migration` goal writes into the next migration, also when the
  semantic model did not change, and that replaces the triggers' function; the old function is dropped one release
  later (deprecated first, rule 4 of `deliver-a-request`).
* **Startup only checks:** `guardVersions()` sends no DDL; it refuses to start with a new `E-SGR-SPR` error when a
  table of an aggregate with asynchronous writes has no guard or an older one than the library needs, naming the table
  and the migration to run.
* **Existing schemas:** a schema guarded at runtime before this issue already has `semantic_graph_version_guard_1` and
  its triggers; the first generated migration creates them idempotently (`CREATE OR REPLACE FUNCTION`, triggers only
  when missing), so it applies to both.
* ADR-36 changes to name the migration as the place of the guard; ADR-43 and ADR-36 then describe one mechanism.
* **Security:** the application's login no longer needs to create functions or triggers.

## Dependencies

* `keep-the-generated-asynchronous-writes-deterministic` (the guard's tombstone statement binds its time)

## Acceptance Criteria

* The generated migration of an aggregate with asynchronous writes and a version creates its version guard, and from
  generation 3 its insert guard; a build test fails when one of them is missing.
* A change of the guard's body produces a new migration with a new function version, also without a model change.
* The application's start sends no DDL for the guard and fails with an `E-SGR-SPR` error and its mitigation when a
  table has no guard or an older one; with a separate migration login the application's login needs no right to create
  functions or triggers.
* A schema guarded at runtime before this issue migrates without error, through the gateway.
* ADR-36 names the migration as the place of the guard.
* A library upgrade that changes only the guard produces a migration of the next schema generation (N1).
* An instance of the earlier release started after the migration leaves its guard in place, and stale saves are
  still refused (N2).
* Failure paths (N3): a start against a schema without the guard fails with its error and names the migration; a
  schema guarded at runtime before migrates and keeps refusing stale saves.

## Tasks

- [x] Scenarios first (the migration creates the guard, a separate login starts without creating it, a start without it fails, a schema guarded at runtime migrates, an earlier release after the migration); move the guard into the generated migration; the startup check; ADR-36 and ADR-39; the user guide.
- [x] Added on this pull request (maintainer, 2026-12-22): a Java DSL with method chaining for every statement the library translates to SQL, in `declare-semantic-graph-queries-on-the-librarys-own-repositories`.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The generated migration creates the version guard and, from generation 3, the insert guard; a build test fails when one is missing. | `RelationalSchemaTranslator` writes the guard with every table of an aggregate with asynchronous writes from schema generation 4 (`SqlDatabase.GUARDS_GENERATION`); `AggregateStatementTranslatorTest.theMigrationOfTheGuardsGenerationCreatesTheGuardsAndTheStartOnlyChecksThem`; scenario `relational-schema-migrator-creates-the-version-guard-in-the-migration` through a real gateway: both triggers exist, and a write of version 3 over 1 is refused with `E-SGR-SQL-6`. | Verified |
| A change of the guard's body produces a new migration with a new function version, also without a model change. | `aChangedGuardBodyNeedsANewFunctionVersionAndSchemaGeneration` pins the body's SHA-256 to `semantic_graph_version_guard_1` and asks for the next function version and schema generation when it changes; `ModelReleasesTest.keepsAMigrationOfAnEarlierSchemaGeneration...`: an unchanged model released at an earlier generation gets the next migration with the guard. | Verified |
| The start sends no DDL and fails with an `E-SGR-SPR` error and mitigation when a table has no guard or an older one; a separate application login needs no right to create functions or triggers. | From generation 4 `guardVersions()` and a repository only run `SqlDatabase.versionGuardCheck`; scenario `starts-the-repositories-without-creating-the-guard` (a login that may only read and write rows starts, and the guard is unchanged); scenario `refuses-to-start-without-the-version-guard`: `E-SGR-SPR-24` naming `wallet` and the migration to run. | Verified |
| A schema guarded at runtime before this issue migrates without error, through the gateway. | Scenario `migrates-a-schema-guarded-at-runtime`: migration 2 applies, both triggers exist, a stale write is refused. Money Trail's release 1 schema migrates in `MoneyTrailReleaseSwitchIT` and `FollowTheMoneyCucumberIT` (39 gateway tests). | Verified |
| ADR-36 names the migration as the place of the guard. | ADR-36 and ADR-39 (generation 4); the user guide's section on the repositories and the row of `E-SGR-SPR-24`. | Verified |
| A library upgrade that changes only the guard produces a migration of the next schema generation (N1). | The plugin writes a compatible version when the generation advances on an unchanged model (`ModelReleasesTest`); the digest test forces the generation's advance. | Verified |
| An instance of the earlier release started after the migration leaves its guard in place, and stale saves are still refused (N2). | Scenario `keeps-the-guard-when-an-earlier-release-starts`: repositories of schema generation 3 start after the migration; the guard function's source is unchanged and a stale write is refused. | Verified |
| Failure paths (N3). | The two scenarios above on a start without the guard and on a schema guarded at runtime. | Verified |

## Trace Targets

* dsn~stale-asynchronous-saves-refused-at-apply~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-35, ADR-36, ADR-39, ADR-43, `AggregateStatementTranslator.guard`,
`SemanticGraphRepositories.guardVersions`, `RelationalSchemaTranslator` (the append-only trigger), the plugin's
`migration` goal (ADR-39: released migrations are written again with their recorded generation), Money Trail's
releases, the pre-merge check of PR #62 (2026-12-22).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion becomes a scenario or a build test. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~stale-asynchronous-saves-refused-at-apply~1` exists. | |
| dependencies-done | REQUIRED | PASS | `keep-the-generated-asynchronous-writes-deterministic` is done (GH-61). | |
| open-questions-resolved | REQUIRED | PASS | N1 and N2 answered in the design and the criteria (maintainer, 2026-12-22, "confirm all"). | |
| scope-stays-in-bounds | FLAG | PASS | The PostgreSQL module, the plugin's migration goal, and the repositories' start. | |
| failure-paths-tested | FLAG | PASS | N3: a start without the guard, a schema guarded at runtime, an earlier release after the migration. | |
| one-semantic-model-for-every-store | FLAG | PASS | No model change. | |
| through-the-gateway | FLAG | PASS | The migration runs through the gateway. | |

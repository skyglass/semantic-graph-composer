# GH-95 Switch Between the Gateway and the Database's Own Driver by the JDBC URL

**Milestone:** OS-2

## Goal

A client application runs unchanged through SQL Gateway Composer and on PostgreSQL's own JDBC driver straight to the
database, switched by its JDBC URL alone (maintainer, 2026-12-16; split from
`load-the-sql-generation-of-each-database-as-a-plugin`, A1, maintainer, 2026-12-25).

## Design (maintainer, 2026-12-16 and 2026-12-25)

* **The same library on both connections:** the same annotations, `SemanticGraphTemplate`, Spring Data repositories,
  semantic and native queries, graph queries, schema and Flyway migrations, and the same `E-SGR` errors (A3: the
  Hibernate adapter is test-only and not part of this list).
* **One difference, asynchronous writes:** they exist only through the gateway. On a direct connection an aggregate
  marked `@AsynchronousWrites` is written synchronously, without the gateway's marker, and the library warns once at
  start (`W-SGR-`) that its writes are synchronous on this connection; the client's code does not change.
* **Which connection it is (A4):** a `jdbc:sgc:` URL is the gateway. A `jdbc:postgresql:` URL can reach the gateway's
  PostgreSQL protocol or the database itself, so the library probes once at start with a command only the gateway
  answers (`SHOW GATEWAY SCHEMAS`; plain PostgreSQL answers it with SQLSTATE `42601`); `semantic-graph.connection:
  gateway | database` is a check of the probe, not an override (D2, maintainer, 2026-12-25): a setting that disagrees
  with the connection refuses the start with an `E-SGR` error naming both.
* **Proven both ways (D3, maintainer, 2026-12-25):** the scenarios of `aggregate-repository` that hold on both
  connections (`@both-connections`: saves, finds, deletes, the optimistic refusal, and append-only aggregates) run once
  through the gateway and once on the database's own driver, with the same expected results; the scenarios of the
  gateway's own behaviour (asynchronous saves, outcomes, deadlines, keys) run through the gateway only. The demo and the
  contract kit run on the direct connection in `find-and-choose-the-sql-generation-of-the-database-as-a-plugin`.
* **One switch (D1, maintainer, 2026-12-25):** on the database the repositories write with a copy of the model in which
  every aggregate has synchronous writes.
* **It amends** `constr~sql-gateway-composer-as-the-database~1`: the gateway is the recommended connection, the one
  that makes the database replicable and replayable, not the only one; an ADR records the direct connection.
* **Security:** the direct connection uses the database's own login; no credential is written by the library.

## Dependencies

* `apply-the-relational-schema-through-the-gateway`
* `test-the-library-at-every-level-against-the-gateway`

## Acceptance Criteria

* A client application runs unchanged through SQL Gateway Composer and on PostgreSQL's own JDBC driver, switched only
  by its JDBC URL: every scenario of `aggregate-repository` tagged `@both-connections` passes on both connections with
  the same results (D3).
* On a direct connection, an aggregate with `@AsynchronousWrites` is written synchronously, and one `W-SGR` warning
  at start names the aggregates whose writes are synchronous on this connection.
* The probe tells the gateway from the database on a `jdbc:postgresql:` URL; a `semantic-graph.connection` setting
  that disagrees with the connection refuses the start with an `E-SGR` error naming both.

## Tasks

- [x] Specify the scenarios; write the probe, the setting, and the warning.
- [x] Run the acceptance scenarios and the contract kit on both connections; amend
  `constr~sql-gateway-composer-as-the-database~1` with an ADR for the direct connection.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Implementation Notes

* `ConnectionKind` (semantic-graph-spring) tells the connection: a `jdbc:sgc:` URL without a probe, otherwise one
  `SHOW GATEWAY SCHEMAS`; `42601` is the database, any other answer the gateway; a probe that aborts a transaction rolls
  it back. `E-SGR-SPR-28` (setting disagrees), `E-SGR-SPR-29` (no such connection), `E-SGR-SPR-30` (no connection at
  start), all `FIX_DEPLOYMENT`.
* `SemanticGraphRepositories.connection(String)` returns the repositories on the connection the probe told; on the
  database with a copy of the model whose aggregates all have synchronous writes, and the warning `W-SGR-SPR-1`, logged
  once and kept in `warnings()`. `semantic-graph.connection` is a component of `SemanticGraphProperties`.
* The test kit's `TestSchema.databaseDataSource()` reaches the database behind the gateway with the schema's own role.
  The glue of `aggregate-repository` takes its data source from the running suite; the suite
  `AggregateRepositoryOnTheDatabaseCucumberIT` sets it to the database for the `@both-connections` scenarios.
* ADR-53 records the decision; the constraint `constr~sql-gateway-composer-as-the-database~1` keeps its ID and names the
  second connection. The demo and the contract kit on the direct connection moved to
  `find-and-choose-the-sql-generation-of-the-database-as-a-plugin` (D3).

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The `@both-connections` scenarios of `aggregate-repository` pass on both connections with the same results. | `AggregateRepositoryThroughTheGatewayCucumberIT` (20 scenarios) and `AggregateRepositoryOnTheDatabaseCucumberIT` (the 6 tagged ones on PostgreSQL's own driver). | Verified |
| On a direct connection an aggregate with `@AsynchronousWrites` is written synchronously, with one `W-SGR` warning naming it. | Scenario "Write an aggregate with asynchronous writes synchronously on the database": warning, saved and found at once at version 1, no `sgc:` marker, a stale copy refused with `E-SGR-SPR-2`. | Verified |
| The probe tells the gateway from the database; a disagreeing setting refuses the start naming both. | Scenario outline "Tell the gateway from the database by one probe" (three connections); scenario "Refuse a configured connection that disagrees with the data source"; `ConnectionKindTest` (11 tests). | Verified |

## Trace Targets

* req~switch-between-the-gateway-and-the-databases-own-driver~1
* dsn~the-databases-own-driver-as-a-second-connection~1
* dsn~sql-generated-by-a-module-per-database~1

## Planning Audit

Overall: PASS

Sources read: this changeset, its umbrella `load-the-sql-generation-of-each-database-as-a-plugin`, the gap review A1 to
A5 and D1 to D4 (maintainer, 2026-12-25), `constr~sql-gateway-composer-as-the-database~1`, ADR-32, ADR-35, the
repositories and their glue, the test gateway environment, the reference project's user guide on `SHOW GATEWAY`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its scenarios and tests. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-53 exist. | |
| dependencies-done | REQUIRED | PASS | Both dependencies are done. | |
| open-questions-resolved | REQUIRED | PASS | D1 to D4 confirmed; Q-94-1 (the probe) asked in a handoff, the fallback treats any other answer as the gateway. | |
| scope-stays-in-bounds | FLAG | PASS | The demo and the contract kit moved to the next slice (D3). | |
| failure-paths-tested | FLAG | PASS | E-SGR-SPR-28 to 30 each have a test. | |
| one-semantic-model-for-every-store | FLAG | PASS | The direct connection writes with the same model, its write mode switched in one place. | |
| through-the-gateway | FLAG | PASS | The gateway stays the recommended connection; the direct one is chosen by the URL. | |

# GH-19 Write Aggregates Asynchronously with Idempotency Keys

**Milestone:** OS-1

## Goal

Give every asynchronous write of an aggregate the gateway's idempotency key, derived from the aggregate's identity and version, so a resend after a lost answer takes effect once.

## Design

Confirmed in the gap review G1 to G9 (maintainer, 2026-12-17).

* **The key (G1, G4):** every save writes the version it loaded plus one, and its transaction carries the key
  `<Aggregate>:<identity>:<version>` of that new version, the identity percent-encoded, so a space or a quote cannot
  break the marker `/* sgc: async key='...' */`. Two instances that change the same version would send the same key,
  and the gateway would answer the second as a resend without comparing its statements: a note for SQL Gateway
  Composer asks it to refuse a resend whose statements differ.
* **Hibernate (G2):** its `StatementInspector` sees only SQL with `?` placeholders, never the identity or the version, so
  012 builds the key only in the library's own repository; `012.2-give-hibernate-writes-their-idempotency-keys` sends
  Hibernate's key with `SET LOCAL sgc.idempotency_key`.
* **The version (G3):** `@AggregateVersion` on a `long` field; the semantic model names the concept's version
  attribute, a `BIGINT` column `NOT NULL DEFAULT 0`, so adding it to a released aggregate is a compatible change. The
  annotation processor refuses an `@AsynchronousWrites` aggregate without a version (`E-SGR-PROC-11`). JPA's `@Version`
  stays refused on such an aggregate (RI-7).
* **One key per transaction (G5):** `save(aggregate)` is one transaction with one key; in a Spring transaction that
  saves several aggregates the first save gives the key, the later ones the plain marker; a transaction that saves an
  aggregate with asynchronous writes and one without is refused before a statement is sent (RI-5, `E-SGR-SPR-3`).
* **The repository (G6):** `SqlDatabase.aggregateStatements` generates the `SELECT`, `INSERT`, `UPDATE`, and `DELETE` of a
  concept and its link tables (`semantic-graph-sql-postgresql`); `SemanticGraphRepository<T, ID>` in
  `semantic-graph-spring` maps the fields of the annotated class and sends them through the application's data source.
  A save of a synchronous aggregate is refused when another instance changed it since it was loaded
  (`E-SGR-SPR-2`); an asynchronous one has no row count, so a stale save changes nothing when the gateway applies it.
  Relationships to value objects are not saved yet (`E-SGR-SPR-4`). The persistence port of backlog 018 stays OS-4.
* **Read your own writes (G7):** `sql-gateway-composer.commit` moves to the reference project's `main` (`0a4ef5e`) with
  its GH-80. On the test gateway a read in the session of an asynchronous commit does not wait for its apply yet, so the
  tests wait for the apply, and a note for SQL Gateway Composer asks why (found while implementing; reported to the
  maintainer). A read after a synchronous save sees it at once (`aggregate-repository-saves-and-finds-an-aggregate`).
* **Proof (G8):** a resend of the same save is answered with `W-SGC-96` ("was in the write log already") and stored once;
  without a key the gateway takes the resend as a new transaction (`GeneratedStatementsThroughTheGatewayIT`).
  Money Trail's two `transfer-money` scenarios run through the gateway; "the fact 'money transferred' is recorded
  once" moves to 013 (domain events).
* **The driver (G9):** markers are read only on the gateway's PostgreSQL protocol (RI-10), so the repository's
  asynchronous saves use PostgreSQL's driver to the gateway, as today.
* **Security:** none beyond the data source's own login; the key holds the aggregate's identity, which the statements
  already hold.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

Money Trail books a transfer: the transfer and both accounts are saved in one transaction with the transfer's key, and a
resent booking changes the balances once (`transfer-money`).

## Acceptance Criteria

* The scenarios of `idempotent-asynchronous-writer` and `aggregate-repository` pass against the gateway.
* An aggregate with asynchronous writes but no version fails the build with `E-SGR-PROC-11`.
* A test with `@SemanticGraphTest` writes and reads an aggregate through the library's own repository, without an ORM
  (moved from `test-the-library-at-every-level-against-the-gateway`, G1, maintainer, 2026-12-16).
* Money Trail's `transfer-money.books-a-transfer` and `transfer-money.takes-a-resent-transfer-once` pass through the
  gateway.

## Tasks

- [x] `@AggregateVersion`, the version in the semantic model, its column, and the processor's check.
- [x] The aggregate statements of the SQL module and `SemanticGraphRepository` with the marker and the key.
- [x] Rewrite ADR-9: the database's SQL module and the library's repository add the marker to the writes they generate; the Hibernate statement inspector does the same for the optional adapter (P4, maintainer, 2026-12-16); a new ADR for the key.
- [x] Add `req~persist-aggregates-through-the-gateway~1` for the library's own aggregate repository, keep the Hibernate requirement for the adapter, and update `doc/system_requirements.md` (P5, maintainer, 2026-12-16).
- [x] Money Trail books transfers through the repository.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~write-aggregates-asynchronously-with-idempotency-keys~1
* req~persist-aggregates-through-the-gateway~1
* dsn~asynchronous-writes-by-the-gateways-leading-marker~1
* dsn~idempotency-keys-from-the-aggregates-identity-and-version~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-9, RI-5, RI-7, RI-10, the persistence feature and its
requirements, Money Trail's `transfer-money` backlog and scenarios, the reference project's ADR-150,
`WriteModeMarker`, and `WriteIntakeAsynchronousWrites`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to scenarios of a requirement or Money Trail, or to an `@SemanticGraphTest` test. | |
| trace-targets-exist | REQUIRED | PASS | The requirements, ADR-9, and the new ADR are written with the issue. | |
| dependencies-done | REQUIRED | PASS | `prove-the-generated-statements-through-a-real-gateway` is GH-1. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G9 confirmed (maintainer, 2026-12-17). | |
| scope-stays-in-bounds | FLAG | PASS | Hibernate's key is 012.2, the recorded event 013, the persistence port 018, value objects later. | |
| failure-paths-tested | FLAG | PASS | `E-SGR-PROC-11`, `E-SGR-SPR-2`, `E-SGR-SPR-3`, and a resend. | |
| one-semantic-model-for-every-store | FLAG | PASS | The statements and the version come from the semantic model. | |
| through-the-gateway | FLAG | PASS | Every save and read goes through the gateway, the resend proven on a real one. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `idempotent-asynchronous-writer` and `aggregate-repository` pass against the gateway. | `IdempotentWritesThroughTheGatewayCucumberIT` (2 scenarios: a resend answered with `W-SGC-96` "already" and stored once; the next version with a new key) and `AggregateRepositoryThroughTheGatewayCucumberIT` (4 scenarios), on the gateway at `0a4ef5e`. | Verified |
| An aggregate with asynchronous writes but no version fails the build with `E-SGR-PROC-11`. | Scenario `idempotent-asynchronous-writer-refuses-an-asynchronous-aggregate-without-a-version` (`AsynchronousWritesCucumberTest`) and `SemanticModelProcessorTest`, which also covers `E-SGR-PROC-12`. | Verified |
| A test with `@SemanticGraphTest` writes and reads an aggregate through the library's own repository, without an ORM. | `AggregateRepositoryThroughTheGatewayIT.savesAndFindsAnAggregateWithAsynchronousWrites`; `takesAResendWithoutAKeyAsANewTransaction` is the control without a key. | Verified |
| Money Trail's `transfer-money` scenarios pass through the gateway. | `FollowTheMoneyCucumberIT`: `books-a-transfer` and `takes-a-resent-transfer-once` (the booking resent with the transfer's key changes the balances once). | Verified |

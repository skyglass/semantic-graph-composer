# GH-46 Refuse Changes to an Append-Only Aggregate

**Milestone:** OS-1

## Goal

Let an aggregate be written once and never changed: the library only inserts it, its tables are owned by the migration
login, the application's login may only insert and read them, and an update or delete is refused, so a fact, a ledger
block, or an audit record stays as it was written (review of the plan before merging GH-36, maintainer, 2026-12-18).

## Design (proposed, to be confirmed with the maintainer)

* A model row kind `aggregate, append only` (with or without asynchronous writes), and its annotation, generated like
  the others (ADR-20).
* The repository inserts it at version 1 and refuses `save` of a loaded one and `delete` with an `E-SGR-SPR` error
  whose mitigation says to record a new aggregate that names the one it corrects.
* Its idempotency key is `<Aggregate>:<id>:1`; a resend is taken once, a different transaction under the key is refused
  by the gateway (`pin-the-gateway-that-refuses-a-different-resend`).
* It needs no version guard: `guardVersions()` skips it, so the application's login never owns its table (today
  `E-SGR-SPR-9` requires the login to own the table it guards).
* With a separate migration login, the application's role keeps only `INSERT` and `SELECT` on its tables; the
  migration login owns them (D1, option B below).
* **Security:** an update or delete by the application's login is refused by the database itself, through the gateway,
  not only by the library.
* **Refused by a trigger, granted when a migration login exists (D1, option A).** Flyway runs with the application's
  own login (ADR-23), which owns the tables, so grants alone bind nothing. Every table of an append-only aggregate gets a
  trigger `BEFORE UPDATE OR DELETE` that raises SQLSTATE `SGR08`, created by the generated migration with the table;
  when the application configures a separate migration login (`spring.flyway.user`), the library runs the migrations as
  it and then revokes `UPDATE`, `DELETE`, `TRUNCATE` and grants `INSERT`, `SELECT` to the application's login. ADR-43.
* **The grants after every migration (option B, maintainer, 2026-12-20: "confirm b").** A DBA usually grants a client
  every change of its schema's tables by default privileges, so only the revoke binds, and the gateway checks the
  client's grants also for asynchronous writes (`E-SGC-122`). The step runs after the migrations, not in the generated
  script, so released scripts stay as they are and no placeholder is needed; a refused grant is `E-SGR-SPR-21`.
* **Its own code (D2).** `SGR08` is answered as `E-SGR-SPR-20` in the outcome of an asynchronous transaction and as the
  error of a synchronous statement: the aggregate is append-only; record a new aggregate that names the one it corrects.
* **No version, also with asynchronous writes (D3).** `E-SGR-SPR-14` exempts append-only aggregates; their key is always
  `<Aggregate>:<id>:1`.
* **A second aggregate with the same identity (D4).** With asynchronous writes the gateway refuses it under the used key
  (`E-SGR-SPR-12`); with synchronous writes the duplicate key (SQLSTATE `23505`) is answered as `E-SGR-SPR-20` too.
* **Migrations never change a stored row (D5).** The build refuses an attribute of an append-only aggregate replaced by
  another with copied values, with a new `E-SGR-MIG` code; a new optional attribute is allowed and stays empty in the
  rows written before it.
* Decided (gap review before merging GH-44, maintainer, 2026-12-19: "confirm all").

## Dependencies

* `pin-the-gateway-that-refuses-a-different-resend`

## Demo Slice (the driving example)

Proven by scenarios through the gateway (D7); the demo slice moves to demo 4, Fact Tracing
(`demonstrate-fact-tracing-with-a-tamper-evident-ledger`), which needs append-only facts and ledger blocks. Money
Trail's `MoneyTransferred` facts are already append-only in their event table.

## Acceptance Criteria

* An append-only aggregate is inserted once; saving it again changed, or deleting it, is refused by the repository with
  its error and mitigation, and the user guide's error table lists the code.
* An update or delete sent by the application's login past the library is refused by the database through the gateway.
* `guardVersions()` skips append-only aggregates, and their tables are owned by the migration login.
* The model's processor refuses an append-only aggregate with a version attribute, with its error and mitigation.
* An update or delete of an append-only aggregate's row is refused with `SGR08` by its trigger, also with a single
  login; with a separate migration login the application's role holds only `INSERT` and `SELECT` (D1).
* A refused asynchronous transaction's outcome is `E-SGR-SPR-20`, none of it applied; a synchronous one fails with
  `E-SGR-SPR-20` (D2).
* An append-only aggregate with asynchronous writes and no version gets its repository, never `E-SGR-SPR-14` (D3).
* A second synchronous aggregate with the same identity fails with `E-SGR-SPR-20`; an asynchronous one under the used
  key with `E-SGR-SPR-12` (D4).
* The build refuses replacing an attribute of an append-only aggregate with copied values (D5).
* ADR-43 is promoted to `draft` with its evidence.

## Tasks

- [x] Scenarios, the model kind and annotation, the repository's refusal, the generated grants.
- [ ] Run `scripts/local-ci.sh --affected`; record the acceptance evidence.

## Trace Targets

* req~write-aggregates-asynchronously-with-idempotency-keys~1
* req~persist-aggregates-through-the-gateway~1
* dsn~append-only-aggregates-refused-changes-by-the-database~1

## Planning Audit

Overall: PASS

Sources read: this issue; the changesets of GH-38, GH-40, GH-42, GH-44; ADR-23, ADR-35, ADR-36; `SemanticGraphRepositories`
(`E-SGR-SPR-9`, `E-SGR-SPR-14`), `RelationalSchemaTranslator` (`CopyValues` writes an `UPDATE`), the Flyway setup (one
login). Gap review before merging GH-44 (maintainer, 2026-12-19: "confirm all"): D1 option A to D7.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion proves one of the two requirements or ADR-43. | |
| trace-targets-exist | REQUIRED | PASS | Both requirements exist; ADR-43 is proposed. | |
| dependencies-done | REQUIRED | PASS | GH-38 (the pin that refuses a different resend) is done. | |
| open-questions-resolved | REQUIRED | PASS | One login (D1), codes (D2, D4), keys (D3), migrations (D5) decided. | |
| scope-stays-in-bounds | FLAG | PASS | A standard "corrects" relationship stays a later question. | |
| failure-paths-tested | FLAG | PASS | Update, delete, duplicate identity, migration backfill, both write modes. | |
| one-semantic-model-for-every-store | FLAG | PASS | The model kind generates the trigger, the grants, and the repository's rules. | |
| through-the-gateway | FLAG | PASS | Scenarios run through the real gateway. | |

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Saving an append-only aggregate again or deleting it is refused with its error and mitigation, listed in the guide. | Scenarios `refuses-deleting-an-append-only-aggregate`, `refuses-a-second-append-only-aggregate-with-the-same-identity`; guide row `E-SGR-SPR-20`. | Verified |
| An update or delete past the library is refused by the database through the gateway. | Scenario `refuses-changing-an-append-only-aggregate-past-the-library` (`SGR08`). | Verified |
| `guardVersions()` skips append-only aggregates, whose tables the migration login owns. | Every append-only scenario calls `guardVersions()` on a table without a version; `grants-a-separate-application-login-...`. | Verified |
| The processor refuses an append-only aggregate with a version. | Scenario `refuses-an-append-only-aggregate-with-a-version` (`E-SGR-PROC-14`). | Verified |
| The trigger refuses with `SGR08` also with one login; a separate application login holds only `INSERT` and `SELECT` (D1). | `givesTheTablesOfAnAppendOnlyAggregateATriggerThatRefusesUpdatesAndDeletes`; scenario `grants-a-separate-application-login-only-inserts-and-reads-of-an-append-only-aggregate`. | Verified |
| A refused asynchronous transaction is `E-SGR-SPR-20`, none of it applied; a synchronous one fails with it (D2). | Scenario `refuses-an-asynchronous-change-of-an-append-only-aggregate-when-the-gateway-applies-it`; `answersAChangeOfAnAppendOnlyAggregateAsRefusedWithItsOwnCode`. | Verified |
| An asynchronous append-only aggregate without a version gets its repository (D3). | Scenario `refuses-a-second-asynchronous-append-only-aggregate-under-its-used-key` saves it under `Receipt:r-1:1`. | Verified |
| A second synchronous one fails with `E-SGR-SPR-20`; an asynchronous one with `E-SGR-SPR-12` (D4). | The two duplicate-identity scenarios above. | Verified |
| The build refuses replacing an attribute of an append-only aggregate with copied values (D5). | Scenario `refuse-replacing-an-attribute-of-an-append-only-aggregate-with-copied-values` (`E-SGR-MIG-8`); `ModelChangeTest`. | Verified |
| ADR-43 is `draft` with its evidence. | `doc/design/architecture_decisions.md`, the trace. | Verified |

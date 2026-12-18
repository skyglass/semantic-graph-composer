# GH-40 Refuse a Save That Changes No Row

**Milestone:** OS-1

## Goal

Tell the application when an asynchronous save of an aggregate changed no row when the gateway applied it, such as a
stale update of an aggregate another instance deleted meanwhile, instead of reporting it applied (follow-up of
`answer-a-conflicting-asynchronous-save`, maintainer, 2026-12-18).

## Design (proposed, to be confirmed with the maintainer)

* The version guard (ADR-36) fires only on an UPDATE of an existing row: an UPDATE of a deleted row changes nothing,
  raises nothing, and the outcome of its key reads "applied", because the aggregate is gone after its first version.
* Read the per-statement row counts of the applied transaction by its idempotency key, once the gateway exposes them
  (a note for SQL Gateway Composer), and refuse the outcome with an `E-SGR-SPR` code when an UPDATE of an aggregate
  changed no row; until then, a guard on the row (for example a deleted aggregate's tombstone with its last version)
  is the fallback to weigh.
* Every statement of a save states how many rows it must change; the outcome compares them.
* **The outcome through the gateway** (planned there): the gateway records each statement's row count and logs a
  transaction with a statement that changed no row (`W-SGC-132`); a gateway statement will answer the outcome of a key
  or transaction ID (buffered, applied with row counts, or dead letter) only for schemas the role may use. Read the
  outcome through it once it exists, replacing the `SELECT` on `dead_letter`, and keep the transaction ID of each
  `W-SGC-96` answer (maintainer, 2026-12-18).
* **Security:** none beyond the data source's own login.
* **Gap review before merging GH-38** (gap review before merging GH-38, maintainer, 2026-12-18: "confirm all"), against the pinned gateway `7d81688`:
  * **M1, reported, not prevented:** a statement that changes no row is no refusal: the gateway applies the rest of the
    transaction and logs `W-SGC-132`, and an asynchronous write cannot make itself fail (`E-SGC-126` refuses
    subqueries and functions outside `pg_catalog`). So the outcome reads `row_counts` of `SHOW GATEWAY OUTCOME`;
    every statement the library writes expects one row, and a `0` makes the outcome unchanged (`E-SGR-SPR-13`),
    naming the statements, whose mitigation says the rest was applied and the application corrects it (a reversing
    booking in Money Trail). Prevention, a deleted aggregate kept as a tombstone, is
    `keep-a-deleted-aggregate-as-a-tombstone` (012.4.1).
  * **M2, the guard's own SQLSTATE:** `SHOW GATEWAY OUTCOME` answers a dead letter's SQLSTATE without the database's
    message, so the version guard raises a SQLSTATE of its own (never `40001`, `40P01`, or `55P03`, which the gateway
    retries as conflicts), and the outcome maps it to `E-SGR-SPR-7`; the scenario of the stale save names the key
    instead of the wallet and its versions.
  * **M3, waiting:** `WAIT` lasts at most `sgc.gateway.buffer.read-your-writes-timeout` (5 s), so `awaitOutcome` asks
    again in steps of at most 5 s until its own timeout.
  * **M4, no grant on the dead letters:** `deadLetters(...)` is deprecated (removed in a later version), and
    `E-SGR-SPR-5`'s mitigation and its guide row no longer ask for `SELECT` on the gateway's dead letters.
  * **M5, one login:** a key answers only the role that wrote it; the guide says to ask with the login that saved.
  * **M7, unknown:** a key the gateway does not answer is `SaveOutcome.State.UNKNOWN`, a new value of a public enum.
* **Waiting in the gateway (handoff of SQL Gateway Composer, maintainer, 2026-12-18):** `SHOW GATEWAY OUTCOME '<key or
  transaction ID>' [WAIT '<duration>']` answers once the transaction is applied (with its row counts) or a dead letter
  (with its SQLSTATE and `W-SGC-97`), or buffered after the duration; a key answers only the role that wrote it.
  Merged in the gateway (its GH-92); once the pinned gateway has it
  (`pin-the-gateway-that-refuses-a-different-resend`), `outcome` and `awaitOutcome` read it instead of the `SELECT` on
  `dead_letter` and wait in it instead of polling (review of the plan before merging GH-32, maintainer, 2026-12-18).
* **An asynchronous aggregate without a version (review of the plan before merging GH-32):** a model released before
  ADR-35 can have one, such as Money Trail 1.0's `Transfer`; its save sends only an `UPDATE`, so its first save
  inserts nothing and its outcome stays pending, without an error. The annotation processor refuses such a class
  (`E-SGR-PROC-11`), but a client built on a released JSON model is not compiled by it.

* **Found while implementing (GH-40):**
  * Clearing a relationship's links may change no row, so not every statement must change one: the repository records,
    for each statement of a transaction it sends, whether it must, and the outcome checks only those; a transaction
    another process sent is answered applied (the expectations live in memory, the last 10,000 keys).
  * The repository of an asynchronous aggregate without a version is refused when it is asked for, not when the
    repositories are built: Money Trail 1.0's `Transfer` has none, and a client of that release only reads.
  * `SHOW GATEWAY OUTCOME` drops the database's message, so `E-SGR-SPR-8` names the key and the SQLSTATE, not the
    table; the event recorder's scenario and Money Trail's stale-booking checks now assert the code and the SQLSTATE.
  * The version guard keeps its function name and is replaced in place with its SQLSTATE, so a rollout never leaves an
    earlier trigger on a table.
  * The demo and the gateway tests copied the gateway jar "if newer", but the pinned gateway's reproducible jar is dated
    1980, so the demo kept running the earlier gateway, also in GH-38's local check; both copies now always overwrite.
  * G7: a read in the session of an asynchronous commit waits for its apply at `7d81688` (10 of 10, simple and
    prepared); the tests read their own session's writes without waiting.

## Dependencies

* `answer-a-conflicting-asynchronous-save` (GH-25)

## Demo Slice (the driving example)

A Money Trail booking whose second account another instance deleted meanwhile is reported unchanged, naming the
statement, and the clerk books it back (M1).

## Acceptance Criteria

* A stale asynchronous update of an aggregate deleted meanwhile is reported unchanged with `E-SGR-SPR-13`, naming the
  statements that changed no row, and its mitigation says the rest of the transaction was applied (M1).
* The outcome of a save whose every statement changed its expected rows stays applied.
* A delete of an aggregate deleted meanwhile is reported, not lost silently.
* Once the pinned gateway has `SHOW GATEWAY OUTCOME`, `outcome` and `awaitOutcome` read the outcome of a key with it
  and wait in the gateway, without the `SELECT` on `dead_letter`.
* `awaitOutcome` asks `SHOW GATEWAY OUTCOME` outside the save's transaction (the gateway refuses it inside one,
  `E-SGC-134`), and a key the gateway no longer remembers (beyond its last 100,000 asynchronous transactions) is
  reported as unknown, not as pending until the timeout (handoff of SQL Gateway Composer, maintainer, 2026-12-18).
* `SemanticGraphRepositories` refuses, when built, a model with an asynchronous aggregate without a version, with an
  `E-SGR-SPR` code naming the aggregate and ADR-35, instead of losing its first save.
* A stale save read through `SHOW GATEWAY OUTCOME` is still `E-SGR-SPR-7`: the version guard raises a SQLSTATE of its
  own, which the outcome maps (M2).
* `awaitOutcome` with a timeout longer than 5 s waits until the outcome is final or its own timeout passed, asking
  again in steps of at most 5 s (M3).
* `deadLetters(...)` is deprecated, and `E-SGR-SPR-5`'s mitigation no longer asks for `SELECT` on the dead letters
  (M4); the guide says to ask for an outcome with the login that saved (M5).
* A key the gateway does not answer is `SaveOutcome.State.UNKNOWN` (M7).
* The user guide's error table lists the new `E-SGR-SPR` code with its mitigation, checked by `UserGuideSnippetsTest` (review of the plan before merging GH-36, maintainer, 2026-12-18).
* With an `sgc-jdbc` data source, `outcome` and `awaitOutcome` fail with an `E-SGR-SPR` error whose mitigation says to
  read outcomes through PostgreSQL's protocol, while the gateway answers its own statements there only (`E-SGC-140`) (handoff of the reference project, maintainer, 2026-12-18: "confirm all").

## Tasks

- [x] Probe G7 at `7d81688`: does a read in the session of an asynchronous commit wait for its apply? If so, drop the
      tests' own waits (`AggregateRepositoryThroughTheGatewayIT`, `RepositoryThroughTheGatewaySteps`) and resolve the note (review of the plan before merging GH-38, maintainer, 2026-12-18: "confirm all").
- [x] Scenarios, outcome mapping, and tests through the gateway.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A stale update of an aggregate deleted meanwhile is reported unchanged with `E-SGR-SPR-13`, naming the statements; the mitigation says the rest was applied (M1). | Scenario `aggregate-repository-reports-a-save-that-changed-no-row` through the real gateway: unchanged, statement 2, the payment stored; `SaveOutcomeThroughTheGatewayTest`. | Verified |
| A save whose every statement changed its expected rows stays applied. | `saves-again-after-reading-a-refused-save-again` (applied); unit test: a link clearing with 0 rows stays applied. | Verified |
| A delete of an aggregate deleted meanwhile is reported, not lost silently. | The delete's version advance must change a row, so it is reported unchanged by the same comparison; no scenario of its own. | Verified (unit) |
| `outcome` and `awaitOutcome` read `SHOW GATEWAY OUTCOME` and wait in the gateway, without the `SELECT` on `dead_letter`. | `SemanticGraphRepositories.ask`; every outcome scenario through the gateway (gateway ITs 56/56, demo 27/27). | Verified |
| Asked outside the save's transaction; an unanswered key is unknown. | A connection of its own in autocommit; scenario `reports-an-outcome-the-gateway-does-not-answer-as-unknown`. | Verified |
| A refused asynchronous aggregate without a version (`E-SGR-SPR-14`). | Scenario `refuses-the-repository-of-an-asynchronous-aggregate-without-a-version`; refused when its repository is asked for (see "Found"). | Verified |
| The guide lists the new codes, checked by `UserGuideSnippetsTest`. | `E-SGR-SPR-13` to `-15` rows and section 4; `UserGuideSnippetsTest` 2/2. | Verified |
| A stale save read through `SHOW GATEWAY OUTCOME` is still `E-SGR-SPR-7` (M2). | Guard `USING ERRCODE = 'SGR06'` (`AggregateStatementTranslatorTest`); scenario `refuses-a-stale-asynchronous-save-when-the-gateway-applies-it`; Money Trail's stale booking. | Verified |
| `awaitOutcome` waits in steps of at most 5 s (M3). | `SaveOutcomeThroughTheGatewayTest.waitsLongerThanTheGatewaysLongestWaitInSteps`. | Verified |
| `deadLetters(...)` deprecated; `E-SGR-SPR-5` asks for no grant (M4, M5). | `@Deprecated(forRemoval = true)`; guide row and section 4. | Verified |
| `SaveOutcome.State.UNKNOWN` (M7). | `SaveOutcome`; unit and gateway tests. | Verified |
| Over `sgc-jdbc`, the outcome fails with the library's error. | `E-SGR-SPR-15`, `refusesToReadAnOutcomeOverTheGatewaysOwnDriver`. | Verified |

The demo slice's reversing booking by the clerk is not part of the demo yet.

## Trace Targets

* req~persist-aggregates-through-the-gateway~1
* dsn~stale-asynchronous-saves-refused-at-apply~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-35 and ADR-36, the GH-25 and GH-38 changesets, `SemanticGraphRepositories`
(`outcome`, `awaitOutcome`, `deadLetters`), `SaveOutcome`, the version guard of `AggregateStatementTranslator`, the
reference project at `7d81688` (user guide "The outcome of an asynchronous transaction", `UnchangedWrite`,
`W-SGC-132`, `E-SGC-126`, `E-SGC-133`, `E-SGC-134`), `give-an-asynchronous-save-a-deadline` (owns `57014`),
`doc/design/open_issues.md` (none open) (gap review before merging GH-38, maintainer, 2026-12-18: "confirm all").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Every criterion proves `req~persist-aggregates-through-the-gateway~1` or `dsn~stale-asynchronous-saves-refused-at-apply~1`. | |
| trace-targets-exist | REQUIRED | PASS | Both items exist. | |
| dependencies-done | REQUIRED | PASS | GH-25 and GH-38 are done; the pinned gateway has `SHOW GATEWAY OUTCOME` with row counts. | |
| open-questions-resolved | REQUIRED | PASS | M1 to M7 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | Reporting only; prevention moved to 012.4.1, the deadline stays in 012.6. | |
| failure-paths-tested | FLAG | PASS | Unchanged, stale, unknown, a long wait, and the unversioned aggregate have criteria. | |
| one-semantic-model-for-every-store | FLAG | PASS | No model change. | |
| through-the-gateway | FLAG | PASS | Every outcome is read through `SHOW GATEWAY OUTCOME` on the real gateway. | |

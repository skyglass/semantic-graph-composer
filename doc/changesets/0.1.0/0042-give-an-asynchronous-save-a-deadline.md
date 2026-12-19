# GH-42 Give an Asynchronous Save a Deadline

**Milestone:** OS-1

## Goal

Make the outcome of an asynchronous save final when the client stops waiting: the save carries a deadline, and a save
the gateway has not applied by then never lands later; it is refused instead (handoff of SQL Gateway Composer,
maintainer, 2026-12-18). Today `awaitOutcome` answers pending after its wait, and the save may still land minutes
later.

## Design (proposed, to be confirmed with the maintainer)

* The gateway's write mode marker takes a deadline after the key (`deadline='5 s'`, in ms, s, or min); a write not
  applied by then becomes a dead letter without running, and `SHOW GATEWAY OUTCOME` answers it with SQLSTATE `57014`
  and `W-SGC-139`.
* The gateway decides when the transaction's apply starts: until then `SHOW GATEWAY OUTCOME` answers it buffered, also
  after its deadline (D1). A dead letter is final: a resend under its key gets the same answer and is never applied.
* The library writes the deadline on the first, keyed marker of a transaction only; it covers the whole transaction
  (D2). The deadline comes from the property `semanticgraph.async.deadline` (default 30 s) or
  `SemanticGraphRepositories.deadline(Duration)`, not from `awaitOutcome`, which is called after the save (D5). The
  library maps the dead letter (SQLSTATE `57014`, `W-SGC-139`) to a refused `SaveOutcome` with `E-SGR-SPR-17`, whose
  mitigation says to find the aggregates again and save them again.
* **A retry after a refusal gets a new key (D4, option A).** The key `<Aggregate>:<id>:<version>` would not change
  when the application finds the aggregate again after a refusal (the version did not move), so the gateway would answer
  the retry as a resend of the dead letter, or refuse it as different (`E-SGR-SPR-12`); this holds for every refusal
  (`E-SGR-SPR-7`, `-8`, `-17`). The repositories remember the keys whose outcome they read as refused, in memory
  like the row-count expectations, and the next save of that aggregate at that version gets a retry key
  (`<Aggregate>:<id>:<version>:<n>`, n from 2); a resend of a lost answer, with no refusal read, keeps the plain key.
  After a restart the repositories know no refusal: the application reads the outcome before it saves again, as the
  guide says. This changes the idempotency key of ADR-35, which records it.
* A synchronous save whose commit timed out or lost its connection is an unknown outcome, `E-SGR-SPR-16`, also when
  it commits inside a Spring transaction: `SemanticGraphTransactionManager` maps it as it maps `E-SGC-131` (D6).
* A resend across a rollout that changed the deadline is a different transaction for the gateway and is refused with
  `E-SGR-SPR-12`; the guide says so (D7).
* Uses the pin of `pin-the-gateway-that-refuses-a-different-resend`, which has the deadline in the marker (the reference project's `7d81688` or later); no second pin (review of the plan before merging GH-36, maintainer, 2026-12-18).
* **Security:** none; the refusal names only the key.

* **Found while implementing (GH-42):**
  * The property is `semantic-graph.async.deadline`, under the library's existing prefix `semantic-graph`, not
    `semanticgraph.async.deadline`. The library offers no repositories bean, so the application passes it:
    `repositories.deadline(properties.async().deadline())`.
  * A deadline under a millisecond is refused with `E-SGR-SPR-18`.
  * Spring rolls back after a failed commit, and on a lost connection the failed rollback replaced the commit's error;
    `SemanticGraphTransactionManager` keeps `E-SGR-SPR-16` through that rollback.
  * A copy of the repositories (`deadline(...)`, `schemaGeneration(...)`) did not share which tables had their
    version guard, and created it again inside a transaction (`E-SGC-93`); every copy now shares it.
  * Probe at `7d81688`: a 1 ms deadline made 10 of 10 two-statement transactions dead letters (`57014`,
    `W-SGC-139`), none of their statements applied; a 30 s deadline was applied.

## Dependencies

* `pin-the-gateway-that-refuses-a-different-resend`
* `refuse-a-save-that-changes-no-row` (reads `SHOW GATEWAY OUTCOME`)

## Demo Slice (the driving example)

A clerk's booking that the gateway cannot apply within its deadline is answered as refused, so the clerk books it
again with the accounts' current versions, and the first booking never lands afterwards.

## Acceptance Criteria

* Every asynchronous transaction carries a deadline on its first, keyed marker, `semanticgraph.async.deadline` (default
  30 s) or `deadline(Duration)`; a test through the gateway shows the deadline covers every statement of the
  transaction (D2, D5).
* A save not applied by its deadline is answered as refused with an `E-SGR-SPR` error naming its key, and its changes
  never appear in the tables afterwards.
* `awaitOutcome(key)` without a timeout waits for the save's deadline plus 5 s of grace in the gateway, and so answers
  applied or refused, never pending, unless the apply has not reached the transaction yet; an explicit shorter timeout
  may answer pending (D1).
* After a refusal (`E-SGR-SPR-7`, `-8`, or `-17`) read through the repositories, the next save of the aggregate at
  the same version is sent under a retry key and applied: a scenario through the gateway books a transfer that missed
  its deadline again and sees it applied, and a resend of a lost answer still keeps the plain key (D4, ADR-35).
* The user guide's error table lists the new `E-SGR-SPR` code with its mitigation, checked by `UserGuideSnippetsTest` (review of the plan before merging GH-36, maintainer, 2026-12-18).
* A synchronous save whose wait timed out or was aborted is reported as an unknown outcome naming the aggregate and its version, since the gateway may still apply it; the mitigation says to find the aggregate again before saving, never to resend (a handoff, maintainer, 2026-12-18). It is `E-SGR-SPR-16`, from the repository and from `SemanticGraphTransactionManager` at the commit of a Spring transaction (D6).
* The guide says that a resend across a rollout that changed the deadline is refused as different (`E-SGR-SPR-12`) (D7).

## Tasks

- [x] Scenarios through the gateway, red first.
- [x] Deadline in the marker, the mapping of the dead letter, the configuration property.
- [x] The retry key after a read refusal; update ADR-35 (the key) and the guide's section on resends.
- [x] `E-SGR-SPR-16` in the repository and in `SemanticGraphTransactionManager`; guide rows for `-16` and `-17`.
- [x] Run `scripts/local-ci.sh`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Every asynchronous transaction carries a deadline on its first, keyed marker, from `semantic-graph.async.deadline` (30 s) or `deadline(Duration)`; it covers every statement (D2, D5). | `writesTheDeadlineOnTheFirstKeyedMarkerOnly`; `bindsTheDeadlineOfAsynchronousTransactionsWithItsDefault`; scenario `refuses-a-save-the-gateway-did-not-apply-by-its-deadline` (payment and wallet, neither applied). | Verified |
| A late save is refused with an `E-SGR-SPR` code naming its key, and its changes never appear. | `E-SGR-SPR-17`; the same scenario; `MoneyTrailLateBookingIT`. | Verified |
| `awaitOutcome(key)` without a timeout waits for the deadline plus 5 s, so it answers refused, not pending (D1). | The scenario awaits without a timeout; `waitsForAnOutcomeUntilTheDeadlineAndTheGatewaysLongestWaitPassed`. | Verified |
| After a refusal is read, the next save at the same version goes under a retry key and is applied; a resend keeps the plain key (D4, ADR-35). | Scenario `saves-again-under-a-retry-key-after-a-refusal` (`Payment:p-1:1:2` applied); `sendsTheNextSaveUnderARetryKeyOnlyAfterARefusalWasRead`; `takes-a-resent-write-once`. | Verified |
| The guide lists the new codes, checked by `UserGuideSnippetsTest`. | Rows `E-SGR-SPR-16` to `-18`, section 4; `UserGuideSnippetsTest` 2/2. | Verified |
| A synchronous save whose wait was cut is an unknown outcome naming the aggregate and its version, also at a Spring commit (D6). | `E-SGR-SPR-16`; `SynchronousSaveWithAnUnknownOutcomeTest` (repository and transaction manager, fake connection). | Verified (unit) |
| The guide says a resend across a rollout that changed the deadline is refused as different (D7). | Section 4, "A deadline". | Verified |

## Trace Targets

* req~persist-aggregates-through-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: this issue; 012.4 (GH-40) and its changeset; ADR-35, ADR-36; `SemanticGraphRepositories`,
`SemanticGraphRepository`, `SemanticGraphTransactionManager`; the reference project's `WriteDeadline` and its user
guide ("Producers and deadlines", dead letters) at `7d81688`. Gap review before merging GH-40 (maintainer,
2026-12-19: "confirm all" for D1, D2, D4 option A, D5, D6, D7).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion proves `req~persist-aggregates-through-the-gateway~1` with a scenario through the gateway or a unit test. | |
| trace-targets-exist | REQUIRED | PASS | `req~persist-aggregates-through-the-gateway~1` exists. | |
| dependencies-done | REQUIRED | PASS | The pin (GH-38) and `SHOW GATEWAY OUTCOME` (GH-40) are done. | |
| open-questions-resolved | REQUIRED | PASS | D1 to D7 confirmed; the gateway's deadline semantics read from its code and guide. | |
| scope-stays-in-bounds | FLAG | PASS | The retry key (D4) is needed for the demo slice; it changes ADR-35, recorded in this issue's tasks. | |
| failure-paths-tested | FLAG | PASS | Deadline refusal, retry after a refusal, synchronous timeout, resend across a rollout. | |
| one-semantic-model-for-every-store | FLAG | PASS | No model change. | |
| through-the-gateway | FLAG | PASS | Every scenario runs through the real gateway. | |

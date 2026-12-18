# GH-38 Pin the Gateway That Refuses a Different Resend

**Milestone:** OS-1

## Goal

Run against a gateway that refuses a different transaction under an idempotency key it already has, so a stale save
whose key equals another instance's is refused instead of answered as a resend, and tell the application never to
retry such a refusal (maintainer, 2026-12-18).

## Design (proposed, to be confirmed with the maintainer)

* Move `sql-gateway-composer.commit` to the gateway's merge commit of its PR #93, `0c1c115`, or later (handoff of SQL
  Gateway Composer, maintainer, 2026-12-18): it has the GF-1 fix (`8230d83`), `SHOW GATEWAY OUTCOME`, and the refusal of a
  different resend from `6665f81`, which keeps a digest of each key's first
  transaction (statements, values, search path, role) and refuses another transaction under the key with `E-SGC-131`
  (SQLSTATE `22023`).
* Map that refusal to an `E-SGR-SPR` error whose mitigation says to find the aggregates again and save the next
  version, never to resend.
* Drop the same-key caveat of ADR-36 and of the note "A resend that is no resend" in `doc/design/open_issues.md`.
* **Security:** none; the refusal names only the key, never the other transaction.
* **Where the refusal surfaces (N2, decided):** at `COMMIT`, not at the keyed statement (`AggregateRepositoryThroughTheGatewayIT`).
  The repository maps it when it commits itself; inside an application's transaction only the transaction manager sees
  the commit, so the library adds `SemanticGraphTransactionManager`, Spring's `JdbcTransactionManager` that answers
  `E-SGR-SPR-12`, provided by the Spring Boot auto-configuration (maintainer, 2026-12-18: "confirm a"). The one class
  that reads the gateway's codes is `GatewayAnswers`, the only exception `GatewayCodesArchitectureTest` allows
  (maintainer, 2026-12-18: "confirm 1").
* **Found on the new pin:** the gateway decides an asynchronous write from grant snapshots and refuses one that reads
  another relation (`ON CONFLICT`, a subquery) with `E-SGC-126`, and a parameter bound in binary with `E-PG-10`; the
  library writes neither, and the tests that did were corrected.
* **GF-1 fixed (handoff of SQL Gateway Composer, maintainer, 2026-12-18):** the gateway lost a session's next asynchronous transaction after a committed
  synchronous one because pgjdbc sends a connection's later `COMMIT`s as a prepared statement that the relay judged
  only when it was first prepared; the fix is the merge commit of SQL Gateway Composer's PR #89, which its next
  handoff names. The pin includes it.
* **The outcome statement (review of the plan before merging GH-32, maintainer, 2026-12-18):** the pin also includes
  the gateway's GH-92, `SHOW GATEWAY OUTCOME`, which `refuse-a-save-that-changes-no-row` reads.
* **Gap review before merging GH-36 (maintainer, 2026-12-18: "confirm all"):**
  * **N1, the pin:** the reference project's `main` at `7d81688` (its PR #97) or later, not `0c1c115`: it adds the
    confirmation of a grant refusal by a fresh catalog read (PR #95) and the deadline in the marker that
    `give-an-asynchronous-save-a-deadline` needs, so one pin and one rebuild serve both issues. Every change between
    `0a4ef5e` and the new pin in the driver, the markers, the dead letters, and the error codes is read first, and the
    gateway integration tests and the demo run on the new pin before any other work.
  * **N2, where the refusal surfaces:** `E-SGC-131` comes from the gateway's write intake; a first test records
    whether the application sees it at the keyed statement or at `COMMIT`. At the statement, the repository maps it;
    at `COMMIT`, Spring's transaction manager throws, and the library maps it in a transaction synchronization or a
    connection wrapper; the design records which.
  * **N3, resends that differ for a reason:** a resend after a rollout (release 2 writes one column more) and a retry
    that rebuilt its event time (`@RecordedAt`) are both refused as different; the mitigation says to find the
    aggregate again, since the first transaction was applied and the version moved on, and the user guide says to
    keep the event time once per business operation.
  * **N4, the guide follows the new code:** the mapping adds `E-SGR-SPR-12`, so `UserGuideSnippetsTest` fails until the
    guide's error table has its row; section 8 of the guide names the new pin and drops the rule of sessions of their
    own.
  * **N5, the grant refusal:** the guide's note on a write refused for a missing grant (`E-SGC-122`, retried at once or
    after one second) is checked against the new pin's fresh catalog read and corrected where it changed.
  * **Product review:** persona: a client developer running two instances; outcome: a different resend is refused at
    once with what to do next, instead of lost or reported applied; risk: a resend that differs for a reason (N3);
    measure: `GatewayFindingsIT` (GF-1) green without `@Tag("pending")`, and a different resend refused within one
    round trip.

## Dependencies

* `answer-a-conflicting-asynchronous-save` (GH-25)

## Demo Slice (the driving example)

Two Money Trail instances that send different changes under the same key: the second is refused at once.

## Acceptance Criteria

* A different transaction under a used key is refused with the library's error and its mitigation, and nothing of it
  is applied.
* A true resend (the same statements and values) is still answered once as a resend.
* The gateway contract has a rule for the refusal, on the stand-in and the real gateway.
* The pinned gateway includes `SHOW GATEWAY OUTCOME` (the gateway's GH-92) and the deadline in the marker (its PR #97),
  at `7d81688` or later, and the gateway integration tests and the demo pass on it (N1).
* A test shows where the application sees `E-SGC-131`, and the library maps it there (N2).
* A resend after a rollout and a retry with a rebuilt event time are refused with the library's error, whose
  mitigation says to find the aggregate again (N3).
* The user guide's error table lists `E-SGR-SPR-12`, enforced by `UserGuideSnippetsTest`, its section 8 names the new
  pin without the rule of sessions of their own, and its note on a missing grant matches the new pin (N4, N5).
* The pinned gateway includes the GF-1 fix: `GatewayFindingsIT` (GF-1) runs without `@Tag("pending")` and passes,
  and `guardVersions()` no longer needs autocommit to avoid it (OI-14) (handoff of SQL Gateway Composer, maintainer, 2026-12-18).

## Tasks

- [x] Read the reference project's changes from `0a4ef5e` to the new pin; move the pin, rebuild the pinned gateway, and
      run the gateway integration tests and the demo on it (N1).
- [x] The test of where `E-SGC-131` surfaces (N2).
- [x] Contract rule, mapping, scenarios through the gateway.
- [x] Update the gateway version named in the user guide's aggregate repository page, and drop its rule of sessions of
  their own once GF-1 is fixed (gap review before merging GH-34, N4).
- [x] Run `scripts/local-ci.sh`; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A different transaction under a used key is refused with the library's error and its mitigation, and nothing of it is applied. | Scenarios `idempotent-asynchronous-writer-refuses-a-different-save-under-a-used-key` and `...-in-a-transaction` through the real gateway (`IdempotentWritesThroughTheGatewayCucumberIT`, 4/4): `E-SGR-SPR-12` naming the key, the payment kept at 30, version 1; `SemanticGraphTransactionManagerTest` (3/3). | Verified |
| A true resend is still answered once as a resend. | `idempotent-asynchronous-writer-takes-a-resent-write-once`; the contract rule takes the same transaction again. | Verified |
| The gateway contract has a rule for the refusal, on the stand-in and the real gateway. | `GatewayContract.refusesADifferentTransactionUnderAUsedKeyAtCommitAndTakesTheSameOneAsAResend`: `GatewayStandInContractTest` 6/6, `RealGatewayContractIT` 6/6. | Verified |
| The pin is `7d81688` or later, and the gateway integration tests and the demo pass on it (N1). | `sql-gateway-composer.commit` = `7d816880cb068e43f4673c07b84ae87b88993221`; `scripts/local-ci.sh --affected`: library ok (313 s), 0 warnings, trace without defects in 411 items. **Correction (GH-40):** the demo's run (140 s, Money Trail ITs 20/20) used the earlier gateway `0a4ef5e`, because its copy of the reproducible gateway jar, dated 1980, was never "newer"; GH-40 copies it always, and the demo passed on `7d81688` there (27/27). | Verified in GH-40 |
| A test shows where the application sees `E-SGC-131`, and the library maps it there (N2). | `AggregateRepositoryThroughTheGatewayIT.refusesADifferentTransactionUnderAUsedKeyAtCommit`: refused at `COMMIT`; mapped by the repository and `SemanticGraphTransactionManager`. | Verified |
| A resend after a rollout and a retry with a rebuilt event time are refused with the library's error, whose mitigation says to find the aggregate again (N3). | The contract refuses another statement (a rollout's) and another value (a rebuilt event time); the scenarios refuse another value with `E-SGR-SPR-12`, whose mitigation says to find the aggregates again and set an event's time once per business operation. | Verified |
| The guide lists `E-SGR-SPR-12` (enforced by `UserGuideSnippetsTest`), names the new pin without the rule of sessions of their own, and its note on a missing grant matches the new pin (N4, N5). | `doc/user-guide/aggregate-repository.md` sections 1, 4, 8, 9; `UserGuideSnippetsTest` 2/2. | Verified |
| GF-1: `GatewayFindingsIT` runs without `@Tag("pending")` and passes; `guardVersions()` no longer needs autocommit (OI-14). | `GatewayFindingsIT` 1/1 in the library build; `SemanticGraphRepositories.guard` commits its statement itself. | Verified |

## Trace Targets

* req~write-aggregates-asynchronously-with-idempotency-keys~1
* dsn~stale-asynchronous-saves-refused-at-apply~1

## Planning Audit

Overall: PASS

Sources read: this changeset, `PLAN.md`, ADR-35 and ADR-36, GH-25's changeset, `doc/user-guide/aggregate-repository.md`,
`UserGuideSnippetsTest`, the reference project from `0a4ef5e` to `7d81688` (`RememberedKey`, `AsynchronousWrites`,
`SgcDatabaseMetaData`), `doc/design/open_issues.md` (none open) (gap review before merging GH-36).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Every criterion proves `req~write-aggregates-asynchronously-with-idempotency-keys~1` or `dsn~stale-asynchronous-saves-refused-at-apply~1`. | |
| trace-targets-exist | REQUIRED | PASS | Both items exist. | |
| dependencies-done | REQUIRED | PASS | GH-25 is done; the gateway's PRs #89, #93, #95, and #97 are merged. | |
| open-questions-resolved | REQUIRED | PASS | None open; N1 to N5 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | The pin, one mapping, and the guide; the deadline itself stays in `give-an-asynchronous-save-a-deadline`. | |
| failure-paths-tested | FLAG | PASS | A different resend, resends that differ for a reason, and a true resend have criteria (N3). | |
| one-semantic-model-for-every-store | FLAG | PASS | No model change. | |
| through-the-gateway | FLAG | FLAG | Where `E-SGC-131` surfaces is unknown until N2's test. | N2 |

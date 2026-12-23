# GH-67 Tell a Caller Whether to Retry, Find Again, or Stop

**Milestone:** OS-2

## Goal

A caller that receives an error of the library knows what to do next without reading its text: retry the same call,
find the aggregate again and apply the change to what is stored, fix the input, or stop (review of a workflow scheduler's practices, maintainer, 2026-12-22). Today the mitigation
says it in words only, so a client retries a conflict that can never succeed, or gives up on an unknown outcome that it
should look up.

## Design (proposed, to be confirmed with the maintainer)

* **Only the errors of a running application (G1, handoff review before merging GH-65, maintainer, 2026-12-23):** every `SPR`, `SQL`, `HIB`, and `TRN`
  code carries one `NextStep` (`RETRY`, `FIND_AGAIN`, `FIX_INPUT`, `FIX_DEPLOYMENT`), and
  `SemanticGraphException.nextStep()` returns it; build errors (`MOD`, `PROC`, `MIG`, `SPEC`) stop the build and carry
  none.
* **Errors that are not the library's exceptions (G2):** `NextStep.of(Throwable)` reads a `SemanticGraphException`,
  and the SQLSTATE of a database error inside Spring's or JDBC's exceptions, such as the guard's `SGR06` and `SGR07`
  (`E-SGR-SQL-6`, `E-SGR-SQL-7`).
* **Unknown outcomes and the gateway (G3):** a cancelled commit or a dropped connection is `FIND_AGAIN`, never
  `RETRY`; the gateway's own `E-SGC` codes wait for its retry classes (asked in the handoff of GH-65) and answer
  `FIND_AGAIN` until then.
* **Names (G4):** `FIX_DEPLOYMENT` instead of a bare stop, for an error an operator fixes: a missing version guard
  (`E-SGR-SPR-24`), a catalog the login cannot read (`E-SGR-SPR-9`).
* **Retry only what is safe (G5):** `RETRY` only for a read and for a write sent under its idempotency key; a
  synchronous write without a key whose outcome is unknown is `FIND_AGAIN`.
* **Checked by the build:** an architecture test fails when a run-time error code has no next step, and the user
  guide's error tables gain the column.
* **Security:** the next step never reveals more than the message does.

## Dependencies

* `refuse-to-rewrite-a-migration-a-deployment-applied` (GH-65)

## Acceptance Criteria

* Every run-time `E-SGR` code has exactly one next step, a build code none, and a test fails for a run-time code
  without one (G1).
* `NextStep.of` answers the guard's `SGR06` inside a Spring exception with `FIND_AGAIN` (G2).
* A conflict, an unknown outcome, a cancelled commit, and a dropped connection answer `FIND_AGAIN`; a refused shape
  `FIX_INPUT`; a missing version guard `FIX_DEPLOYMENT`; only a read or a keyed write answers `RETRY` (G3 to G5).
* The user guide's error tables name each run-time code's next step.

## Tasks

- [x] Scenarios first; `NextStep` on every run-time error; the architecture test; the user guide.
- [x] Run the scoped check; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| One next step per run-time code, none for a build code, a test for a code without one (G1). | `NextStep` maps 34 run-time codes; `NextStepArchitectureTest` scans every module's production sources for run-time and build codes; scenario `gives-no-next-step-for-a-build-error`. | Verified |
| The guard's `SGR06` inside a Spring exception answers `FIND_AGAIN` (G2). | Scenario `finds-again-after-the-version-guard-refused-a-stale-save`; through a real gateway, the stale write of `relational-schema-migrator` is refused inside a `DataAccessException` whose next step is `FIND_AGAIN`. | Verified |
| Conflict, unknown outcome, cancelled commit, dropped connection: `FIND_AGAIN`; refused value `FIX_INPUT`; missing guard `FIX_DEPLOYMENT`; `RETRY` only for a read or keyed write (G3 to G5). | Scenarios `finds-again-after-another-instance-changed-the-aggregate`, `finds-again-when-the-outcome-is-unknown`, `finds-again-after-a-dropped-connection`, `fixes-the-input-for-a-value-outside-an-enumeration`, `fixes-the-deployment-for-a-table-without-its-version-guard`, `retries-reading-the-outcome-of-a-transaction` (only `E-SGR-SPR-5`, a read, is `RETRY`). | Verified |
| The user guide names each run-time code's next step. | The error table of `aggregate-repository.md` has the column; `UserGuideSnippetsTest` checks each row against `NextStep` and compiles the new example. | Verified |

## Trace Targets

* req~tell-a-caller-what-to-do-after-an-error~1
* dsn~errors-with-codes-and-mitigations~1

## Planning Audit

Overall: PASS

Sources read: `ErrorMessage`, the 95 `E-SGR` codes, the guard's SQLSTATEs, the handoff of the reference projects
(pr-286), the gap review before merging GH-65 (handoff review before merging GH-65, maintainer, 2026-12-23).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its check. | |
| trace-targets-exist | REQUIRED | PASS | The requirement is written when the issue starts. | |
| dependencies-done | REQUIRED | PASS | GH-65 is merged with this review. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed; the gateway's codes answer `FIND_AGAIN` until its classes arrive. | |
| scope-stays-in-bounds | FLAG | PASS | Run-time codes only. | |
| failure-paths-tested | FLAG | PASS | Unknown outcomes and database errors are criteria. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | The guard's errors through the gateway. | |

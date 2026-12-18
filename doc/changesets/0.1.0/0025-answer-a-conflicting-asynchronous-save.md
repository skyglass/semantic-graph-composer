# GH-25 Answer a Conflicting Asynchronous Save

**Milestone:** OS-1

## Goal

Tell the application when an asynchronous save changed a version another instance had already changed, and let it
retry by reading again, never by resending the stale write.

## Design (confirmed in the gap review, maintainer, 2026-12-17: "confirm a")

* **G1:** the gateway at `0a4ef5e` has no conflict answer for asynchronous SQL (its `ConcurrencyConflictException`
  belongs to its event-sourcing API), and its digest check (22023) is not in its code yet.
* **G2 (probe through the gateway):** a stale asynchronous `UPDATE … AND version = ?` changes no row at apply and is
  counted as applied: no error, no dead letter, a lost update.
* **G3:** a transaction takes the key of its first save, so two bookings on one account have different keys; the digest
  check alone would not see them.
* **A, chosen:** the version guard (ADR-36): a trigger `BEFORE UPDATE OF version` refuses anything but the stored
  version plus one (`E-SGR-SQL-6`); the asynchronous `UPDATE` names the identity only; an asynchronous delete sets the
  next version first; the gateway keeps the refused transaction as a dead letter and applies none of it;
  `SemanticGraphRepositories.outcome(key)` and `awaitOutcome` answer applied, pending, or refused (`E-SGR-SPR-7`
  conflict, `E-SGR-SPR-8` other), and `guardVersions()` creates the guards (`E-SGR-SPR-9` when it cannot).
* **Found while implementing (OI-14, note for SQL Gateway Composer):** after a committed synchronous transaction the
  gateway loses the session's next asynchronous one; the guard runs in autocommit, outside any transaction.

## Design (as first proposed)


* An asynchronous `UPDATE … WHERE id = ? AND version = ?` cannot report a conflict: the gateway answers it without a row
  count (`W-SGC-96`). The gateway answers a write-write conflict to the client (handoff of SQL Gateway Composer, maintainer, 2026-12-17); the repository maps that answer to
  an error of its own and leaves the retry to the application: read again, decide again, save the new version.
* A resend with the same key and a different statement digest is refused by the gateway (SQLSTATE 22023); the
  repository reports it as a conflict too, since it means another instance wrote that version.
* **Security:** none beyond the data source's own login.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys` (GH-19, done)
* The gateway's conflict answer and its digest check in the pinned version of SQL Gateway Composer.

## Demo Slice (the driving example)

Two Money Trail instances book against the same account version; one booking is applied, the other is answered with a
conflict and succeeds after reading the account again.

## Acceptance Criteria

* A conflicting asynchronous save is answered with the repository's conflict error, and nothing of it is applied.
* A retry that reads again saves the next version.

## Tasks

- [x] Probe the gateway: a stale asynchronous save is lost silently (G2); a guarded one is a dead letter.
- [x] The version guard, the asynchronous statements, `outcome`/`awaitOutcome`/`guardVersions`, ADR-36.
- [x] Scenarios through the gateway and Money Trail's conflicting bookings.
- [ ] Map the gateway's digest refusal (22023) once the pinned gateway has it (note for SQL Gateway Composer).
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~persist-aggregates-through-the-gateway~1
* dsn~idempotency-keys-from-the-aggregates-identity-and-version~1
* dsn~stale-asynchronous-saves-refused-at-apply~1 (ADR-36)

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this issue, ADR-35, the GH-19 and GH-23 changesets, `open_issues.md`, the
reference project's user guide (asynchronous writes, dead letters) and its log applier at `0a4ef5e`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has a scenario | |
| trace-targets-exist | REQUIRED | PASS | the requirement, ADR-35, ADR-36 | |
| dependencies-done | REQUIRED | PASS | GH-19; the gateway's conflict answer replaced by the version guard (G1, A) | |
| open-questions-resolved | REQUIRED | PASS | G1-G3 confirmed; OI-14 a note for the gateway | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | stale save refused whole; other refusals mapped | |
| one-semantic-model-for-every-store | FLAG | PASS | | |
| through-the-gateway | FLAG | PASS | every scenario through a real gateway | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| A conflicting asynchronous save is answered with the repository's conflict error, and nothing of it is applied. | `AggregateRepositoryThroughTheGatewayCucumberIT`, "Refuse a stale asynchronous save when the gateway applies it": the second payment from wallet `w-1` at version 1 is refused with `E-SGR-SPR-7`, the wallet holds 70 at version 2, and the payment `p-2` is not stored; `MoneyTrailConflictingBookingIT`: the stale booking is refused whole. | Verified |
| A retry that reads again saves the next version. | "Save again after finding the aggregate of a refused save again": `p-3` applied, the wallet holds 20 at version 3; Money Trail: the booking again after reading, balances 20 and 80. | Verified |

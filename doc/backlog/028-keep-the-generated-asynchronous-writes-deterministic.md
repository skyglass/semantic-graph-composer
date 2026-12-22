# Keep the Generated Asynchronous Writes Deterministic

**Milestone:** OS-2

## Goal

Let every asynchronous write the library generates be the same transaction when it is resent: no value the database
chooses at apply time (`now()`, `random()`, `gen_random_uuid()`, `clock_timestamp()`, an identity), because
SQL Gateway Composer will pin such values at intake and refuse the ones it cannot pin (maintainer, 2026-12-22).

## Design (proposed, to be confirmed with the maintainer)

* The library's soft delete writes `deleted_at = now()` (`AggregateStatementTranslator`); it binds the deletion time
  the application chose once per business operation instead, as ADR-35 asks of an event's time.
* A build test runs every statement the PostgreSQL module generates for an asynchronous aggregate through a list of
  non-deterministic functions and fails on any; migrations and synchronous writes are outside it.
* **Security:** none.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys` (done)

## Acceptance Criteria

* Deleting an aggregate asynchronously binds its deletion time; a resend of the deletion is the same transaction.
* The build fails when a generated asynchronous write calls a non-deterministic function.

## Tasks

- [ ] Bind the deletion time; the build test; the user guide's note on times.

## Trace Targets

* dsn~idempotency-keys-from-the-aggregates-identity-and-version~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| one-semantic-model-for-every-store | FLAG | PENDING | | |
| through-the-gateway | FLAG | PENDING | | |

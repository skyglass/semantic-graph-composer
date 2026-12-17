# Record the Domain Events of Every Aggregate

**Milestone:** OS-1

## Goal

Record the domain events of every change of an aggregate in the same transaction, so the gateway's transaction log holds every fact the analytical database derives its state from.

## Design (proposed, to be confirmed with the maintainer)

* An event table per aggregate, generated from the semantic model's `@DomainEvent` types, append-only, with the event's version and JSON payload.
* **One source of truth (handoff of SQL Gateway Composer, maintainer, 2026-12-17):** the event table is the source of truth, written in the same SQL transaction as the state
  rows and under the transaction's idempotency key; the gateway's transaction log carries both, so a replay or a new
  analytical database starts from a checkpoint plus the log, and the event table stays queryable as plain SQL.
* The library's own aggregate repository collects the events an aggregate registered (jMolecules `@DomainEvent` style) and writes them with the change, with SQL from the database's module (ADR-33).
* Moved to OS-1 (handoff of SQL Gateway Composer, maintainer, 2026-12-17), so the gateway's OS-1 demo of time travel and replay runs on the library's annotations; it was in OS-2 for `run-several-applications-of-one-account-together-in-a-business-process` (maintainer, 2026-12-16), which still uses it. Time travel and replay themselves are `replay-from-event-sourcing-checkpoints` and `query-current-state-and-history-in-the-analytical-database` (OS-3); time partitions are `partition-the-event-tables-by-recording-time`.
* The ontology publishes each event type (already done by ADR-4); the graph gets an edge from the event to its aggregate later, when the book asks for it.
* Each recorded event is also provenance (book, chapters 10 and 13): a `prov:Activity` associated with the gateway login as `prov:Agent`, that generated the aggregate's new state; `separate-schema-instances-and-provenance-into-named-graphs` puts it in a named graph.
* **Security:** none beyond the data source's own login.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys` (not the graph: domain events do not need it, P1, maintainer, 2026-12-16)

## Demo Slice (the driving example)

Every change of a demo aggregate records its domain event. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `domain-event-recorder` pass against the gateway.
* The scenario "Record each event as a provenance activity" passes.
* An event written outside its change's transaction is impossible through the library.
* Money Trail records the fact "money transferred" once for a booked transfer, also when the booking is resent (moved
  from `write-aggregates-asynchronously-with-idempotency-keys`, G8, maintainer, 2026-12-17).

## Tasks

- [ ] Generate the event tables, write the event collector, and test both.
- [ ] Promote ADR-19 to `draft`.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~record-the-domain-events-of-every-aggregate~1
* dsn~event-sourcing-checkpoints-on-the-gateways-transaction-log~1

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

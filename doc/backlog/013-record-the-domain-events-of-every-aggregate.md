# Record the Domain Events of Every Aggregate

**Milestone:** OS-3

## Goal

Record the domain events of every change of an aggregate in the same transaction, so the gateway's transaction log holds every fact the analytical database derives its state from.

## Design (proposed, to be confirmed with the maintainer)

* An event table per aggregate, generated from the semantic model's `@DomainEvent` types, append-only, with the event's version and JSON payload.
* Hibernate collects the events an aggregate registered (jMolecules `@DomainEvent` style) and writes them with the change.
* The ontology publishes each event type (already done by ADR-4); the graph gets an edge from the event to its aggregate later, when the book asks for it.
* Each recorded event is also provenance (book, chapters 10 and 13): a `prov:Activity` associated with the gateway login as `prov:Agent`, that generated the aggregate's new state; `separate-schema-instances-and-provenance-into-named-graphs` puts it in a named graph.
* **Security:** none beyond the data source's own login.

## Dependencies

* `keep-the-graph-in-step-with-committed-aggregates`

## Demo Slice (the driving example)

Every change of a demo aggregate records its domain event. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `domain-event-recorder` pass against the gateway.
* The scenario "Record each event as a provenance activity" passes.
* An event written outside its change's transaction is impossible through the library.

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

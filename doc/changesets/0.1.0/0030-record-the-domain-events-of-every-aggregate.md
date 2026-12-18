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
* Each recorded event is also provenance (book, chapters 10 and 13): a `prov:Activity` associated with the client's
  login (`recorded_by`) as `prov:Agent`, that generated the aggregate's new state; the first proposal named the gateway
  login, which G3 superseded; `separate-schema-instances-and-provenance-into-named-graphs` puts it in a named graph.
* **Security:** none beyond the data source's own login.

## Design (from the gap review before merging GH-25, maintainer, 2026-12-18: "confirm all")

* **G1, a refused save records no event:** the event rows share the change's transaction, so the version guard
  (ADR-36) refuses them with it; a scenario proves it.
* **G2, once by its key, not only by the idempotency key:** the primary key of an event row is the aggregate, its
  identity, the aggregate's version, and the event's sequence within the change, so a duplicate refuses its whole
  transaction even while the pinned gateway answers a different resend under the same key as a resend.
* **G3, the provenance names the client:** the gateway applies an asynchronous transaction later under its own role,
  so `current_user` or a column default would name the gateway; the library writes the client's login into the event
  row itself. Confirmed: the gateway applies with its own login, and the client's role, kept with its idempotency key,
  is not readable by the client (maintainer, 2026-12-18).
* **G4, the recording time is the client's:** the event row holds the client's commit time, which
  `partition-the-event-tables-by-recording-time` partitions by, and the gateway's apply time when the gateway exposes it.
* **G5, two versions:** the event type's version (`@DomainEvent`) and the aggregate's version are separate columns,
  and the scenarios name both.
* **G6, deletes:** an asynchronous delete advances the version first (GH-25); deleting an aggregate records its
  closing event, such as "account closed", at that version.
* **G7, Money Trail:** the scenarios are written in Money Trail's words, "money transferred" on a booked transfer
  (`specify-the-driving-example-from-the-book` is done).
* **G8, GF-1:** after a committed synchronous transaction on its session, the gateway at `0a4ef5e` loses the next
  asynchronous transaction, state and events together, without an error (gateway finding GF-1, OI-14); the outcome of a
  key (`awaitOutcome`) covers the events, which share its transaction, until the gateway fixes it.
* **G9, no event alone:** the repository offers no way to save an event outside a change, and an architecture test
  keeps it so.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys` (not the graph: domain events do not need it, P1, maintainer, 2026-12-16)

## Demo Slice (the driving example)

A booked Money Trail transfer records "money transferred" once, also when the booking is resent; a stale booking refused at apply records nothing; closing an account records "account closed" (G1, G6, G7).

## Acceptance Criteria

* The scenarios of `domain-event-recorder` pass against the gateway.
* The scenario "Record each event as a provenance activity" passes.
* An event written outside its change's transaction is impossible through the library.
* Money Trail records the fact "money transferred" once for a booked transfer, also when the booking is resent (moved
  from `write-aggregates-asynchronously-with-idempotency-keys`, G8, maintainer, 2026-12-17), and a second row of the
  same event is refused by its key (G2).
* A stale save refused when the gateway applies it records no event (G1).
* The provenance activity names the client's login, not the gateway's role, also for an asynchronous write (G3).
* Every event row holds the client's recording time, the event type's version, and the aggregate's version (G4, G5).
* Deleting an aggregate records its closing event (G6).
* The repository has no way to save an event outside a change; an architecture test keeps it so (G9).

## Tasks

- [x] Generate the event tables, write the event collector, and test both (ADR-38).
- [x] ADR-38 details ADR-19's event tables; ADR-19 becomes `draft` with `replay-from-event-sourcing-checkpoints`, which
  implements its checkpoints and replay (maintainer, 2026-12-18, option a).
- [x] Keep every released migration as released when the library writes more for the same model (ADR-39).
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~record-the-domain-events-of-every-aggregate~1
* dsn~events-recorded-with-their-change~1 (ADR-38)
* dsn~released-models-keep-their-schema-generation~1 (ADR-39)

## Planning Audit

Overall: PASS

Sources read: GH-25 (ADR-35, ADR-36, its changeset), gateway finding GF-1, ADR-19, ADR-23, the `domain-event-recorder`
scenarios; gap review G1-G9 confirmed by the maintainer, 2026-12-18.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has a scenario in Money Trail's words, or the architecture test (G9) | |
| trace-targets-exist | REQUIRED | PASS | the requirement, ADR-38, ADR-39 | |
| dependencies-done | REQUIRED | PASS | GH-19 and GH-25 done | |
| open-questions-resolved | REQUIRED | PASS | registration, recording time, provenance column, schema generation decided (2026-12-18) | |
| scope-stays-in-bounds | FLAG | PASS | time travel, replay, partitions, and the `prov:Activity` triples stay in their issues | |
| failure-paths-tested | FLAG | PASS | refused save (G1), duplicate (G2), SPR-10 and SPR-11, the build's refusals | |
| one-semantic-model-for-every-store | FLAG | PASS | event tables generated from the semantic model's events | |
| through-the-gateway | FLAG | PASS | every scenario through a real gateway | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The scenarios of `domain-event-recorder` pass against the gateway. | `DomainEventRecorderThroughTheGatewayCucumberIT`: 6 scenarios, 6 passed through the gateway (red first: 6 errors before the code, `95f44ab`). | Verified |
| The scenario "Record each event as a provenance activity" passes. | "Record each event as a provenance activity of the client's login": the row's `recorded_by` is the client's login, not `sgc_apply`, at the transfer's version. | Verified |
| An event written outside its change's transaction is impossible through the library. | `DomainEventsArchitectureTest`: only `SemanticGraphRepository` calls `recordEvent()`, and its private `recordEvents` is called only by `save` and `delete`; a public method calling it fails the test (checked by hand). | Verified |
| Money Trail records "money transferred" once for a booked transfer, also when resent, and a second row of the same event is refused by its key. | "Record the events of a change with the change", "Record a resent booking's event once", "Refuse a second row of the same event" (`E-SGR-SPR-8` naming `transfer_event`, none of its writes applied). | Verified |
| A stale save refused when the gateway applies it records no event. | "Record no event for a stale booking refused when the gateway applies it": `E-SGR-SPR-7`, no row of `t-2`. | Verified |
| The provenance activity names the client's login, not the gateway's role, also for an asynchronous write. | As the provenance scenario above, with asynchronous writes applied by the gateway's login. | Verified |
| Every event row holds the client's recording time, the event type's version, and the aggregate's version. | "Record the events of a change with the change": event version 1, aggregate version 1, `recorded_at` 2026-12-18T10:00:00Z, sequence 1. | Verified |
| Deleting an aggregate records its closing event. | "Record the closing event when an account is closed": `AccountClosed` at aggregate version 2, the account gone. | Verified |
| The repository has no way to save an event outside a change; an architecture test keeps it so. | `DomainEventsArchitectureTest` (as above); `RefusedEventsThroughTheGatewayIT`: an event of another aggregate (`E-SGR-SPR-10`) and one without a recording time (`E-SGR-SPR-11`) are refused before the gateway gets the change. | Verified |

Also: `ModelReleasesTest` keeps a generation-1 migration and adds the event tables in the next version (ADR-39);
Money Trail's V1 stays as released, its V2 adds `account_event` and `transfer_event`; `scripts/local-ci.sh` passed
(library 327 s, demo 107 s, no warnings) before the pre-merge additions.

# Replay from Event-Sourcing Checkpoints

**Milestone:** SG-2

## Goal

Rebuild an analytical database from a checkpoint of the current state and the events after it in the gateway's transaction log.

## Design (proposed, to be confirmed with the maintainer)

* A checkpoint is the state tables at a log position of the reference project's transaction log, taken by the gateway's replication.
* Replay applies the events after the checkpoint; the library provides the event-to-state functions of the semantic model.
* Every step follows how the reference project replays its log onto a new database.
* **Security:** none beyond the data source's own login.

## Dependencies

* `record-the-domain-events-of-every-aggregate`

## Demo Slice (the driving example)

The demo is rebuilt from its last event sourcing checkpoint. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `checkpoint-replayer` pass against the gateway and a subscriber database.

## Tasks

- [ ] Write the replay and its tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~replay-from-event-sourcing-checkpoints~1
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

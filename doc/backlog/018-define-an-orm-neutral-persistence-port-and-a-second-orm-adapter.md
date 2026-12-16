# Define an ORM-Neutral Persistence Port and a Second ORM Adapter

**Milestone:** SG-3

## Goal

Prove that the core is ORM-neutral by adding a second adapter (EclipseLink or jOOQ, chosen with the maintainer) on the same semantic model and translator.

## Design (proposed, to be confirmed with the maintainer)

* An ArchUnit test: no class of `annotations`, `model`, `processor`, or `translator` imports an ORM or a framework (ADR-17).
* The adapter gets the same asynchronous-write marker and dialect choice as Hibernate.
* **Security:** none beyond the data source's own login.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys`

## Demo Slice (the driving example)

The demo runs on a second ORM through the persistence port. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The ArchUnit test passes and fails on an ORM import in the core.
* The persistence scenarios pass with the second adapter.

## Tasks

- [ ] Write the ArchUnit test and the adapter.
- [ ] Promote ADR-17 to `draft`.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* dsn~orm-adapters-in-modules-of-their-own~1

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

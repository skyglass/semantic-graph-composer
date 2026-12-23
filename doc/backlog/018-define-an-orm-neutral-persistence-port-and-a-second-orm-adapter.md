# Define an ORM-Neutral Persistence Port and a Second ORM Adapter

**Milestone:** OS-4

## Goal

Prove that the core is ORM-neutral by adding a second adapter (EclipseLink or jOOQ, chosen with the maintainer) on the same semantic model and translator.

## Design (proposed, to be confirmed with the maintainer)

* An ArchUnit test: no class of `annotations`, `model`, `processor`, or `translator` imports an ORM or a framework (ADR-17).
* The adapter gets the same asynchronous-write marker and dialect choice as Hibernate.
* **Security:** none beyond the data source's own login.
* **Events with the change (review of the plan before merging GH-30, maintainer, 2026-12-18):** the port records an aggregate's registered domain events in the
  change's transaction, as the library's own repository does (ADR-38), so every adapter writes them.

* **A fenced application instance stops (maintainer, 2026-12-23, from a handoff):** when the gateway fences a replaced
  application instance and refuses its writes, `NextStep` gives that refusal `FIX_DEPLOYMENT`, never `RETRY` or
  `FIND_AGAIN` (today an unknown SQLException is `FIND_AGAIN`), once SQL Gateway Composer reports such a refusal and
  its SQLSTATE.
* **Resends and refusals of a write under an idempotency key (H2, H3, (maintainer, 2026-12-23), from a handoff):** a resend
  answered with the first transaction's ID is a success; `E-SGC-131` (another transaction under a logged key) is
  `FIX_INPUT`, never retried; `08001` from an unreachable object storage under an exclusive schema is `RETRY` under the
  same key; an outcome not known by its deadline is `FIND_AGAIN`: `SHOW GATEWAY OUTCOME` before any resend.

## Dependencies

* `write-aggregates-asynchronously-with-idempotency-keys`

## Demo Slice (the driving example)

The demo runs on a second ORM through the persistence port. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The ArchUnit test passes and fails on an ORM import in the core.
* The persistence scenarios pass with the second adapter.
* Every adapter of the port records the registered domain events with their change, and a test of the port proves it
  for each adapter (review of the plan before merging GH-30, maintainer, 2026-12-18).
* Every adapter of the port maps a commit the gateway refuses for a different transaction under a used key to
  `E-SGR-SPR-12`, as `SemanticGraphTransactionManager` does for Spring; `GatewayAnswers` moves into the ORM-neutral core (review of the plan before merging GH-38, maintainer, 2026-12-18: "confirm all").
* The reading of outcomes (`SHOW GATEWAY OUTCOME`, the per-statement row-count expectations, the retry keys), the
  deadline of asynchronous transactions, and the unknown outcome of a cut synchronous commit (`E-SGR-SPR-16`) move into
  the ORM-neutral core with `GatewayAnswers`, so the second ORM adapter reports the same outcomes (plan review before merging GH-42, maintainer, 2026-12-19: "confirm all"); earlier: (plan review before merging GH-40, maintainer, 2026-12-19: "confirm all").
* `NextStep` gives a resend answered with the first transaction's ID success, `E-SGC-131` `FIX_INPUT`, `08001` of an exclusive write `RETRY` under the same key, and an unknown outcome `FIND_AGAIN` through `SHOW GATEWAY OUTCOME`; a test covers each. (maintainer, 2026-12-23)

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

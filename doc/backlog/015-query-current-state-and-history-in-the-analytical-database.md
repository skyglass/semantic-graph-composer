# Query Current State and History in the Analytical Database

**Milestone:** OS-3

## Goal

Let an analyst query the current state and the state as of any past time of every concept with SQL, and follow the relationships of the semantic model across that history.

## Design (proposed, to be confirmed with the maintainer)

* History tables with validity periods per aggregate, derived from its events.
* `SemanticQuery.asOf(Instant)` translates into SQL over the history tables.
* **Corrections (handoff of SQL Gateway Composer, maintainer, 2026-12-17):** the history shows a correction as the compensating event that made it; nothing in the history is
  updated in place.
* **Security:** none beyond the data source's own login.
* **Long reads (review of the plan before merging GH-44, maintainer, 2026-12-19).** A long report may run as a long read of the gateway (`sgc.submit_query`, its
  result fetched later from any instance), once the gateway is pinned at a commit that has it (the reference project's
  "Run Long Reads Asynchronously and Fetch Their Results Later").
* **How to send a long read (handoff review before merging GH-46, maintainer, 2026-12-20).** Submit it through
  `sgc-jdbc` or a token login, never through the gateway's PostgreSQL protocol with a password, which the gateway
  refuses (`E-SGC-149`); submit it under a stable key, so a resend answers the first query ID and runs once (the same
  key with another read is refused, `E-SGC-143`); pin the gateway at the merge commit that delivered long reads when the
  issue starts.

## Dependencies

* `replay-from-event-sourcing-checkpoints`
* `declare-semantic-graph-queries-on-the-librarys-own-repositories`
* `write-analytical-queries-in-semantic-sql`

## Demo Slice (the driving example)

The history of one demo aggregate is queried in the analytical database. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `analytical-state-reader` pass.
* Money Trail's four money flow reports (`semanticgraph/queries/*.sql`) run unchanged on the analytical database and
  give the same rows as through the gateway (review of the plan before merging GH-34, maintainer, 2026-12-18).
* A query declared in the semantic graph query language (`@SemanticGraphQuery`, ADR-42) runs on the analytical
  database too, also as of a past time, and gives the same rows as from the relational schema for the current state
  (maintainer, 2026-12-19).
* A query in semantic SQL (`write-analytical-queries-in-semantic-sql`) runs on the analytical database, also as of a
  past time, and gives the same rows as from the relational schema for the current state (maintainer, 2026-12-22).
* The history shows an aggregate up to its delete, kept as a tombstone with its closing event; the current state, and
  the state as of a time after the delete, leave it out (review of the plan before merging GH-44, maintainer, 2026-12-19).

## Tasks

- [ ] Generate the history tables and the as-of translation, with tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~query-current-state-and-history-in-the-analytical-database~1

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

# Keep the Graph in Step with Committed Aggregates

**Milestone:** OS-2

## Goal

Bring every committed change of an aggregate to its vertex and edges, in commit order, and rebuild the graph from the relational state when it fell behind or was lost.

## Design (proposed, to be confirmed with the maintainer)

* Hibernate post-commit listeners or the gateway's change feed (to be decided from the reference project) produce `MERGE` statements of openCypher per changed aggregate and relationship.
* A rebuild reads the tables and link tables and writes the graph in batches.
* A redelivered change has no second effect.
* **Security:** none beyond the data source's own login.

## Dependencies

* `create-the-property-graph-through-the-gateway`

## Demo Slice (the driving example)

Saving a demo aggregate updates its vertices and edges in the same transaction. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `graph-projector` pass.
* A change delivered twice changes the graph once.
* Once the gateway takes graph writes into its write log (OI-13 b), they are written asynchronously with their parameters and replayed from the log, and its contract test is turned around; until then they are written synchronously.
* **Grants of a graph write (review of the plan before merging GH-38, maintainer, 2026-12-18: "confirm all"):** since the pin `7d81688` the gateway decides an asynchronous write from a grant
  snapshot and refuses one that calls a function outside `pg_catalog` (`E-SGC-126`), which `cypher()` of `ag_catalog`
  is; the note OI-13 b asks the gateway for a way to decide the grants of a graph write too, and graph writes stay
  synchronous until both exist.
* A tombstone (`keep-a-deleted-aggregate-as-a-tombstone`) removes its aggregate's vertex as what a graph query asks
  for, but keeps the edges of history that point to it, as SQL does (review of the plan before merging GH-44, maintainer, 2026-12-19).

## Tasks

- [ ] Decide the source of changes with the maintainer.
- [ ] Write the projector, the rebuild, and their tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~keep-the-graph-in-step-with-committed-aggregates~1
* dsn~property-graph-is-a-projection-of-the-relational-state~1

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

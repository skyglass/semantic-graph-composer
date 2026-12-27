# Run the Property Graph on a Native Graph Database

**Milestone:** OS-4

## Goal

Let an application whose graph questions miss their quality goals on PostgreSQL even after tuning keep its graph in a
native graph database (openCypher or ISO GQL, such as Neo4j or Memgraph), from the same semantic model and the same
semantic queries, without giving up that every write goes through the gateway (maintainer, 2026-12-16).

## Design (proposed, to be confirmed with the maintainer)

* **When:** only for a query that `measure-graph-queries-against-the-quality-goals` and
  `tune-the-recursive-sql-on-postgresql` show missing its goal on PostgreSQL; the plugin's SQL stays the default
  (ADR-57; P4, maintainer, 2026-12-27, "confirm all").
* **A graph provider per store:** a `semantic-graph-graph-spi` beside the SQL SPI (ADR-33): the graph schema
  (constraints and indexes instead of labels), the Cypher dialect of the store, parameters, and the driver; loaded like an SQL plugin
  (`load-the-sql-generation-of-each-database-as-a-plugin`). `SemanticQuery` stays store-neutral.
* **Fed from the transaction log:** since the graph is a view of the tables (ADR-57), a native store is a read model
  fed from the gateway's transaction log (option 2 below, `project-the-transaction-log-into-a-native-graph-database`),
  never a second place of writes (P4, maintainer, 2026-12-27, "confirm all").
* **Writes still through the gateway, options:**
  1. *A graph provider in the gateway* (the note "A database provider for a native graph database" in
     `doc/design/open_issues.md`): the gateway replicates its transaction log into the graph database, like its other
     database providers. Strongest consistency story; needs the reference project's work.
  2. *A projection from the transaction log in this library* (`project-the-transaction-log-into-a-native-graph-database`):
     the graph is a read model, eventually consistent, rebuilt by replay. No change of the reference project.
     Recommended first.
  3. *Dual writes from the client* to the gateway and to the graph database: rejected, because a write could reach one
     and not the other, and it breaks `constr~sql-gateway-composer-as-the-database~1`.
* **Consistency, visible:** a graph answer states the transaction-log position it reflects, so a client can wait for
  its own write (read-your-writes by position).
* **Security:** the graph database's credentials come from the deployment's secret store, never from the repository;
  its login reads only, except the projector's.

## Dependencies

* `tune-the-recursive-sql-on-postgresql`
* `load-the-sql-generation-of-each-database-as-a-plugin`
* `replay-from-event-sourcing-checkpoints`

## Demo Slice (the driving example)

Money Trail's deepest "follow the money" question answered from a native graph database fed from the gateway's
transaction log, with the same result rows as from the PostgreSQL plugin's SQL.

## Acceptance Criteria

* The same `SemanticQuery` answers the same rows from the PostgreSQL plugin's SQL and from the native graph database, on the same data.
* No client statement writes to the graph database directly; its data comes only from the gateway's transaction log.
* A graph answer names the log position it reflects, and a client can wait for its own write's position.
* The provider runs the gateway contract kit and the acceptance scenarios of ADR-32 against its store.
* The build lists every rule of the semantic model the native graph database cannot enforce (uniqueness, cardinality,
  value constraints), so no rule the relational schema enforced is lost silently (maintainer, 2026-12-18).

## Tasks

- [ ] Decide the write option with the maintainer; record it as an ADR.
- [ ] Define the graph SPI.
- [ ] Write the native provider and its tests.

## Trace Targets

* dsn~property-graph-on-postgresql-with-apache-age~1
* dsn~sql-generated-by-a-module-per-database~1
* a new ADR on the graph store's provider, added by this issue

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

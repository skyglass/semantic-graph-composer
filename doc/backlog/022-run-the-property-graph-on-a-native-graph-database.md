# Run the Property Graph on a Native Graph Database

**Milestone:** OS-4

## Goal

Let an application whose graph questions miss their quality goals on PostgreSQL even after tuning keep its graph in a
native graph database (openCypher or ISO GQL, such as Neo4j or Memgraph), from the same semantic model and the same
semantic queries, without giving up that every write goes through the gateway (maintainer, 2026-12-16).

## Design (proposed, to be confirmed with the maintainer)

* **When:** only for a query that `measure-graph-queries-against-the-quality-goals` and
  `tune-the-property-graph-on-postgresql` show missing its goal on PostgreSQL; PostgreSQL with Apache AGE stays the
  default (ADR-7).
* **A graph provider per store:** a `semantic-graph-graph-spi` beside the SQL SPI (ADR-33): the graph schema
  (constraints and indexes instead of labels), the Cypher dialect (Apache AGE's `cypher()` wrapper versus plain
  Cypher over Bolt), parameters, and the driver; loaded like an SQL plugin
  (`load-the-sql-generation-of-each-database-as-a-plugin`). `SemanticQuery` stays store-neutral.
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

* `tune-the-property-graph-on-postgresql`
* `load-the-sql-generation-of-each-database-as-a-plugin`
* `replay-from-event-sourcing-checkpoints`

## Demo Slice (the driving example)

Money Trail's deepest "follow the money" question answered from a native graph database fed from the gateway's
transaction log, with the same result rows as from Apache AGE.

## Acceptance Criteria

* The same `SemanticQuery` answers the same rows from Apache AGE and from the native graph database, on the same data.
* No client statement writes to the graph database directly; its data comes only from the gateway's transaction log.
* A graph answer names the log position it reflects, and a client can wait for its own write's position.
* The provider runs the gateway contract kit and the acceptance scenarios of ADR-32 against its store.
* The build lists every rule of the semantic model the native graph database cannot enforce (uniqueness, cardinality,
  value constraints), so no rule the relational schema enforced is lost silently (maintainer, 2026-12-18).

## Tasks

- [ ] Decide the write option with the maintainer; record it as an ADR.
- [ ] Define the graph SPI; move Apache AGE behind it.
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

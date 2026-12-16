# Apply the Relational Schema through the Gateway

**Milestone:** OS-1

## Goal

Give the client application the generated relational schema as versioned migrations, applied through the gateway, from SQL that the library generates itself in a module of its own per database: `semantic-graph-sql-postgresql` first, with no ORM in between (maintainer, 2026-12-16: "keep sql-generation logic as a separate module for each sql database ... without delegation to hibernate").

## Design (proposed, to be confirmed with the maintainer)

* **SQL generation in a module per database (ADR-33):** a database-neutral SPI module, `semantic-graph-sql-spi`, declares what the library generates: the schema (DDL), the writes of an aggregate (`INSERT`, `UPDATE`, `DELETE`, with the gateway's markers), semantic queries, native analytical queries, and the migration of one model version to the next. `semantic-graph-sql-postgresql` implements it for PostgreSQL, Apache AGE included; the SQL of today's `semantic-graph-translator` (`SqlDialect`, `PostgresqlDialect`, `RelationalSchemaTranslator`, `SqlQueryTranslator`, `AgeQueryTranslator`) moves there. The model and the semantic query stay database-neutral. This mirrors the reference project's `sgc-database-spi` and `sgc-database-postgresql`.
* **No delegation to an ORM:** the library generates and checks every statement itself, so it can enforce more than an ORM does: every column of the semantic model, every write's marker, every parameter bound, never a value written into the SQL. Hibernate is an optional adapter for applications that already use JPA (ADR-17), not the source of the SQL; an ORM-free database such as Exasol gets the same library through its own module.
* **Native analytical queries:** the application's own SQL for analysis runs through the same module and the gateway, with its parameters bound, and its tables and columns checked against the semantic model at build time.
* The processor writes `db/migration/V<n>__semantic_graph.sql` with the database's module, for the client's own Spring Boot Flyway.
* An added attribute or relationship is an added migration (expand); a removed one waits for `generate-the-migration-from-the-change-of-the-semantic-model`.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

The demo's relational schema is created through the gateway. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The demo's migrations apply through the gateway on an empty database and on one that has them.
* The SQL of the PostgreSQL module is generated without Hibernate on the class path: an ArchUnit test fails `semantic-graph-sql-spi` or `semantic-graph-sql-postgresql` when either imports an ORM.
* A native analytical query that names a column the semantic model does not have fails the build with an `E-SGR` error naming the query and the column.

## Tasks

- [ ] Add `semantic-graph-sql-spi` and `semantic-graph-sql-postgresql`; move the PostgreSQL SQL there; write the migration writer and the native-query check, with tests.
- [ ] Promote ADR-33 to `draft`.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~persist-aggregates-through-the-gateway-with-hibernate~1
* dsn~concepts-mapped-to-tables-and-link-tables~1
* dsn~sql-generated-by-a-module-per-database~1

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

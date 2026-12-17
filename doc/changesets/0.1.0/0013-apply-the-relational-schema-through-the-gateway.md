# GH-13 Apply the Relational Schema through the Gateway

**Milestone:** OS-1

## Goal

Give the client application the generated relational schema as versioned migrations, applied through the gateway, from SQL that the library generates itself in a module of its own per database: `semantic-graph-sql-postgresql` first, with no ORM in between (maintainer, 2026-12-16: "keep sql-generation logic as a separate module for each sql database ... without delegation to hibernate").

## Design

Confirmed in the gap review G1 to G7 (maintainer, 2026-12-17), with option A for G2 and option C for the layering of G5.

* **Requirement (G1):** `req~apply-the-relational-schema-through-the-gateway~1` in the persistence context, with the use case `relational-schema-migrator`; the Hibernate requirement is not a trace target of this issue.
* **Modules (G5, option C):** `semantic-graph-sql-spi` declares `SqlDatabase` (relational schema, SQL query, graph query, native-query check, migration), `SqlDialect`, `SqlQuery`, and `GraphSqlQuery`. `semantic-graph-sql-postgresql` implements it with `PostgresqlDatabase`, `PostgresqlDialect`, `RelationalSchemaTranslator`, `SqlQueryTranslator`, `AgeQueryTranslator`, and `NativeQueryCheck`. The semantic query (`SemanticQuery`, `QueryPath`, `GraphQuery`) and `Names` move to `semantic-graph-model`, so both sides depend on them without a cycle; `semantic-graph-translator` keeps the facade, the openCypher, and the graph schema. A client passes `new PostgresqlDatabase()` where it passed `new PostgresqlDialect()`; `toAgeSql` is now `toGraphSql`. `ServiceLoader` stays with `load-the-sql-generation-of-each-database-as-a-plugin`.
* **No ORM (G7):** `SqlModulesArchitectureTest` refuses Hibernate, JPA, EclipseLink, jOOQ, and MyBatis in both SQL modules, and the SPI depending on a database module.
* **The migration (G2, option A; G3):** the plugin goal `migration` writes `db/migration/semanticgraph/V1__semantic_graph.sql` from the compiled model into the classes. `SemanticGraphMigrations` applies it with Flyway and the history table `semantic_graph_schema_history`; `semantic-graph-spring` runs it after the application's own Flyway migrations. Found while implementing: Flyway refuses a non-empty schema without its own history table, so the generated migrations baseline at version 0 and run after the application's, never before (ADR-23 amended).
* **Through the gateway (G4):** a probe applied a Flyway script twice through the gateway's PostgreSQL protocol and through `sgc-jdbc`; both worked, so no note for SQL Gateway Composer is needed.
* **Native analytical queries (G6):** `src/main/resources/semanticgraph/queries/<name>.sql` with named parameters. The `check` goal, now after compiling, parses each with JSqlParser and refuses: SQL it cannot read (`E-SGR-SQL-1`), anything but a `SELECT` (`-2`), an unknown table (`-3`) or column (`-4`), and a value written into the SQL (`-5`), naming the query, its line, and the table, column, or value. `SemanticGraphTemplate.nativeQuery(name, parameters)` runs it with every value bound (`E-SGR-SPR-1` for an unknown name).
* **Security:** none beyond the data source's own login; native queries only read, and their values are always bound.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

Money Trail's build writes its migration; its integration tests apply it through the gateway with Flyway, once on an empty schema and again without effect, and answer the native query `accounts-paid-by`.

## Acceptance Criteria

* The demo's migrations apply through the gateway on an empty database and on one that has them.
* The SQL of the PostgreSQL module is generated without Hibernate on the class path: an ArchUnit test fails `semantic-graph-sql-spi` or `semantic-graph-sql-postgresql` when either imports an ORM.
* A native analytical query that names a column the semantic model does not have fails the build with an `E-SGR` error naming the query and the column.
* The scenarios of `relational-schema-migrator` pass, those marked `@gateway` through a real gateway.

## Tasks

- [x] Add `semantic-graph-sql-spi` and `semantic-graph-sql-postgresql`; move the PostgreSQL SQL there; move the semantic query and `Names` to `semantic-graph-model`.
- [x] Write the `migration` goal, `SemanticGraphMigrations` and its Spring Boot wiring, the native-query check, and `nativeQuery`, with tests.
- [x] Specify `req~apply-the-relational-schema-through-the-gateway~1` with five scenarios and their glue.
- [x] Money Trail: the `migration` goal, Flyway through the gateway, the native query `accounts-paid-by`.
- [x] Amend ADR-23; promote ADR-33 to `draft`.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~apply-the-relational-schema-through-the-gateway~1
* dsn~concepts-mapped-to-tables-and-link-tables~1
* dsn~sql-generated-by-a-module-per-database~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-1, ADR-5, ADR-16, ADR-17, ADR-23, ADR-32, ADR-33, the persistence and translation models and features, `011.1` and `007.1`, `doc/design/open_issues.md`, the translator, Spring, and plugin sources, Money Trail's integration tests, and the reference project's modules (`sgc-database-spi`, `sgc-database-postgresql`).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion maps to a scenario, a test, or Money Trail's integration test. | |
| trace-targets-exist | REQUIRED | PASS | The new requirement and ADR-33 exist; the trace passes. | |
| dependencies-done | REQUIRED | PASS | `prove-the-generated-statements-through-a-real-gateway` is done. | |
| open-questions-resolved | REQUIRED | PASS | G1 to G7 confirmed, with options A and C (maintainer, 2026-12-17). | |
| scope-stays-in-bounds | FLAG | PASS | The model difference stays with 007.1, `ServiceLoader` with 011.1, the writes with 012. | |
| failure-paths-tested | FLAG | PASS | Every `E-SGR-SQL` code and `E-SGR-SPR-1` has a test. | |
| one-semantic-model-for-every-store | FLAG | PASS | The migration and the native-query check read the compiled semantic model. | |
| through-the-gateway | FLAG | PASS | The migration and a native query run through `sgc-jdbc` on a real gateway. | |

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| The demo's migrations apply through the gateway on an empty database and on one that has them. | `MoneyTrailSchemaIT.appliesTheGeneratedMigrationOnceThroughTheGateway`: one migration applied, then none, in `./mvnw -f semantic-graph-demo/pom.xml verify -Psql-gateway-composer`. | Verified |
| The SQL of the PostgreSQL module is generated without Hibernate on the class path: an ArchUnit test fails either SQL module when it imports an ORM. | `SqlModulesArchitectureTest.noSqlModuleUsesAnOrm` (`[utest -> dsn~sql-generated-by-a-module-per-database~1]`); neither module depends on an ORM. | Verified |
| A native analytical query that names a column the semantic model does not have fails the build with an `E-SGR` error naming the query and the column. | Scenario `relational-schema-migrator-refuses-a-native-query-with-a-column-the-model-lacks` (`NativeQueriesCucumberTest`) and `NativeQueryCheckTest`: `E-SGR-SQL-4` with the query, its line, and the column. | Verified |
| The scenarios of `relational-schema-migrator` pass, those marked `@gateway` through a real gateway. | `NativeQueriesCucumberTest` (2 scenarios) and `SchemaThroughTheGatewayCucumberIT` (3 scenarios through `sgc-jdbc`) in `./mvnw clean install -Psql-gateway-composer`: no defects in 280 trace items. | Verified |

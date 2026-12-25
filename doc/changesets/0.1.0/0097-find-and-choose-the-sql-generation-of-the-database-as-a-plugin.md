# GH-97 Find and Choose the SQL Generation of the Database as a Plugin

**Milestone:** OS-2

## Goal

The library finds the SQL generation of each database on the class path as a plugin and chooses the one of the
database the application uses, starting with PostgreSQL in this repository (split from
`load-the-sql-generation-of-each-database-as-a-plugin`, A1, maintainer, 2026-12-25).

## Design (maintainer, 2026-12-16 and 2026-12-25)

* **The plugin:** a jar that implements `semantic-graph-sql-spi` (ADR-33) for one database: its DDL, the writes of an
  aggregate with the gateway's markers, semantic and native analytical queries, its graph if it has one, and its
  migrations. It names its database product, the versions it supports, and the SPI version it implements.
* **Loaded by the client, not by the gateway:** the library finds the plugins with `ServiceLoader`, at build time for
  the `migration` goal of `semantic-graph-maven-plugin`, which writes the migrations (A2), and at run time for the
  statements; none or two for one database refuse the start and the build with an `E-SGR` error naming them.
* **Chosen at build time and at run time (G1, maintainer, 2026-12-25):** no connection exists at build time, so the
  Maven plugin chooses by its `database` parameter, by default the only plugin on its class path; at run time the
  library chooses by `semantic-graph.database` or, without it, by the product name the connection reports. A run-time
  database other than the build's refuses the start, since the migrations were generated for the other dialect. The
  three places that construct the PostgreSQL module today (the auto-configuration, `SqlArtifacts`, and
  `ModelReleases`) take the chosen plugin instead.
  The gateway forwards statements and never reads the application's model, and it is a separate project that this one
  never changes; its replication to other databases keeps its own providers.
* **The SPI's version (G3, maintainer, 2026-12-25):** every plugin implements `int spiVersion()` by returning the
  constant `SqlDatabase.SPI_VERSION`, which the compiler copies into the plugin's class, so it records the SPI the
  plugin was built against; a plugin of an incompatible SPI version is refused with an error naming both versions.
* **Row counts (G2, maintainer, 2026-12-25):** whether a statement's row count is final before the commit depends on the
  connection and the write mode, not on the database, and the repositories decide it (ADR-35, ADR-53); it is no part
  of a plugin.
* **The direct connection in the daily build (G4):** split into
  `run-the-driving-example-on-the-databases-own-driver` (011.1.2.1, maintainer, 2026-12-25).
* **Kept small (G5, maintainer, 2026-12-25):** with one plugin the choice is invisible to a client; its value comes
  with the second plugin (`release-a-database-plugin-from-a-repository-of-its-own`), so this slice does only G1 to G3.
* **PostgreSQL first:** `semantic-graph-sql-postgresql` becomes the first plugin, loaded the same way.
* **Security:** only plugins the application depends on are loaded, and none is downloaded at run time.

## Dependencies

* `switch-between-the-gateway-and-the-databases-own-driver-by-the-jdbc-url`

## Acceptance Criteria

* The driving example's migrations and statements come from the PostgreSQL plugin, found by `ServiceLoader`: at build
  time by the Maven plugin's `database` parameter or the only plugin on its class path, at run time by
  `semantic-graph.database` or the product the connection reports.
* A run-time database other than the one the build generated the migrations for refuses the start with an `E-SGR`
  error naming both.
* No plugin, or two for one database, refuse the start and the build with an `E-SGR` error that names them.
* A plugin compiled against an incompatible SPI version is refused with an error naming both versions.

## Tasks

- [x] Specify the plugin's scenarios; write the loading, the choice, and the version check.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Implementation Notes

* `SqlDatabase.SPI_VERSION` and `spiVersion()` (semantic-graph-sql-spi); `PostgresqlDatabase` returns the constant and
  is listed in `META-INF/services/net.skycomposer.semanticgraph.sql.spi.SqlDatabase`.
* `SqlDatabases.onTheClassPath` and `choose`: the configured product, else the one database of the plugins found, else
  the product the connection reports; `E-SGR-SQL-10` (interface version), `-11` (no plugin), `-12` (two plugins).
  These codes refuse a build and a start, so `NextStepArchitectureTest` counts them with the run-time codes.
* `DatabasePlugins` (semantic-graph-spring) adds the check against the database the build recorded
  (`E-SGR-SPR-31`); the auto-configuration's `SqlDatabase` bean uses it with `semantic-graph.database`.
* `semantic-graph-maven-plugin`: the `database` parameter of `migration` and `check`
  (`-DsemanticGraph.database`), `SqlArtifacts.database`, and `ModelReleases.recordTheDatabase`, which writes
  `META-INF/semantic-graph/releases/database` into the sources and the classes; the demo's record is committed.
* G2: the row-count criterion was removed as the connection's (ADR-35, ADR-53). G4 became
  `run-the-driving-example-on-the-databases-own-driver`.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The driving example's migrations and statements come from the PostgreSQL plugin, found by `ServiceLoader`, by the build parameter or the only plugin, and at run time by the setting or the connection. | Scenarios "Choose the only plugin on the class path", "Choose the plugin of the configured database", "Choose the plugin of the database the connection reports"; `DatabasePluginOfTheBuildTest`; the demo's build writes its record `PostgreSQL`. | Verified |
| A run-time database other than the build's refuses the start naming both. | Scenario "Refuse a database other than the one the migrations were generated for" (`E-SGR-SPR-31`). | Verified |
| No plugin, or two for one database, refuse the start and the build with an error naming them. | Scenarios "Refuse a database whose SQL no plugin generates" (`E-SGR-SQL-11`), "Refuse two plugins for one database" (`E-SGR-SQL-12`); `refusesADatabaseNoPluginOfTheBuildGenerates`; the auto-configuration test. | Verified |
| A plugin of an incompatible interface version is refused naming both versions. | Scenario "Refuse a plugin built against another version of the plugin interface" (`E-SGR-SQL-10`). | Verified |

## Trace Targets

* req~choose-the-sql-generation-of-the-database~1
* dsn~sql-generated-by-a-module-per-database~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-33, ADR-35, ADR-53, the gap review G1 to G5 (maintainer, 2026-12-25), the three places
that constructed the PostgreSQL module, the auto-configuration, the `migration` and `check` goals.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion names its scenarios and tests. | |
| trace-targets-exist | REQUIRED | PASS | The requirement and ADR-33 exist. | |
| dependencies-done | REQUIRED | PASS | `switch-between-the-gateway-and-the-databases-own-driver-by-the-jdbc-url` is done (GH-95). | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed; G4 split. Q-96-2 (the product the gateway's drivers report) is asked; the choice asks the connection only with several plugins. | |
| scope-stays-in-bounds | FLAG | PASS | The plugin choice only; the example on the direct connection is its own slice. | |
| failure-paths-tested | FLAG | PASS | Every new code has its scenario. | |
| one-semantic-model-for-every-store | FLAG | PASS | Every plugin translates the one model. | |
| through-the-gateway | FLAG | PASS | The choice sends no statement; the connection is asked only for its product. | |

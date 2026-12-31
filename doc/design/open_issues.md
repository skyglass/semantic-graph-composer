# Open Issues

| ID | Question | Owner |
|---|---|---|
| none | | |

## Notes for SQL Gateway Composer

* A semantic data mesh (`demonstrate-a-semantic-data-mesh-of-the-reusable-ontology-modules`, maintainer, 2026-12-23):
  three data products, each written only through its own gateway service into an exclusive replicable virtual schema
  over its own PostgreSQL, and read by the other products from subscriber replicas. It needs replication to
  subscribers, a replicable virtual schema based on a PostgreSQL schema, reads routed to subscribers, several gateway
  instances, a read-only login of a consumer on a replica, and a way to ask how far a replica is behind.

* A reader of a replicable schema's log for a client (`handle-the-change-events-of-every-table-of-a-replicable-schema`, maintainer, 2026-12-25): the library's
  event handlers need to read an exclusive replicable schema's log by position, with each entry's position, acceptance
  time, transaction ID, idempotency key, statements with their parameters and pinned values, and whether the reference
  applied it (a dead letter never becomes a change event; its `retried_as`); a wait for the next entry; the earliest
  kept position and an error for a position no longer kept; the log's chained checksum to verify what was read; reading
  with the rights of the schema's role. Later, the rows each statement changed (key, values before and after), so an
  application's own SQL becomes translatable too. Today only the gateway's apply reads the log.

* The Keycloak plugin's library in the gateway's jar (GF-4, 2026-12-23): `sgc-gateway` declares `nimbus-jose-jwt`
  with test scope, which overrides the compile scope it has through `sgc-identity-keycloak`, so the packaged jar
  0.1.2 has the plugin without the library and the gateway ends at start with `NoClassDefFoundError:
  com/nimbusds/jose/JOSEException` once an issuer is configured. Drop the test-scoped declaration (or make it compile
  scope) in `sgc-gateway` (`GatewayPackagingIT#theKeycloakPluginHasItsLibrary`, tagged `pending` until then).

* Foreign keys through `sgc-jdbc` (GF-2, 2026-12-20): `getImportedKeys`, `getExportedKeys`, and `getCrossReference`
  answer no rows, so a client reading a schema through `DatabaseMetaData` sees no relationships; answer them as
  PostgreSQL's driver does (`CatalogThroughTheGatewayIT#metadataOfForeignKeys`, tagged `pending` until then).

* Asynchronous writes through `sgc-jdbc` (OI-12): route the statements of a WebSocket session as the PostgreSQL
  protocol's are (`StatementForwarderUseCase`), so the `sgc:` markers, the write log, and `W-SGC-96` work with the
  gateway's own driver.
* PostgreSQL 19 in the gateway's own tests (pre-merge review of GH-107, G2, maintainer, 2026-12-31): the library's test
  kit runs the gateway on `postgres:19` with every test green; the gateway's developer guide pins PostgreSQL 18. Add 19
  to the gateway's own tests, so a release proves it there too.
* A switch of the reference database through replication (G1, maintainer, 2026-12-31): replication of a replicable
  schema to a subscriber database and the promotion of a subscriber, so a deployment moves to a new major version of
  its database without a pause (`move-to-a-new-major-version-of-the-database-without-a-pause`).
* Untyped parameters through `sgc-jdbc` (OI-13 a; no longer needed by the library since ADR-57 answers graph
  questions in plain SQL; kept for clients that bind an untyped value): carry a parameter the client binds with
  `Types.OTHER` as `{"type": "OTHER", "value": ...}` and bind it with `setObject(index, value, Types.OTHER)`, which
  PostgreSQL's driver sends without a type, so PostgreSQL infers it from the statement.
* The role of an asynchronous transaction (`record-the-domain-events-of-every-aggregate`, G3): the gateway applies an
  asynchronous transaction later under its own role, so `current_user` in it names the gateway, not the client.
  Which role does the gateway record at intake (its GH-84 records the session role), and can a client read it with the
  outcome of its key? Until then the library writes the client's login into each event row itself.
* The application as configuration data (`research-applying-a-changed-specification-without-redeployment`, question
  7): answered (handoff of SQL Gateway Composer, maintainer, 2026-12-18): a replicable schema of the application, never the gateway's configuration database;
  replicable schemas are the gateway's second phase.
* A policy enforcement point: the gateway could read the ODRL policies the library publishes with the ontology
  (`attach-governance-policies-to-concepts-and-attributes`) and refuse or mask a statement that reads governed data
  without the right grant, the way the book's governance sidecar runs beside a data product (chapter 11).

* Values drawn per row in a set-based write (maintainer, 2026-12-22, pre-merge check of PR #62): intake refuses
  `gen_random_uuid()` or `random()` in `INSERT ... SELECT` or a multi-row `UPDATE` (`E-PG-18`). It could pin
  them instead: pin one seed at intake, as it pins one drawn value today, and rewrite each per-row call into a
  deterministic function of the seed and the row's key, such as `md5($seed || staging.external_id)::uuid` for
  `gen_random_uuid()` and a number from `md5($seed || key)` for `random()`. Every database computes the same values,
  since the source rows of an exclusive schema are the same at the write's place in the log, and the log keeps one seed
  per write. It needs a stable row key (the source's primary key from the catalog, or an `ORDER BY` on a unique key
  the gateway requires); `nextval()` per row stays refused, since the number of rows is unknown at intake.
  Materializing the rows at intake was not chosen: the log grows with the rows, and intake would have to read the state
  at the write's place in the log. The library itself never sends such a write: it binds every value.

* A statement to start an ingestion run (`declare-data-pipelines-with-annotations`, maintainer, 2026-12-27):
  `START INGESTION RUN <pipeline> FOR PERIOD '<period>' WITH (dry_run = true, ...)` as shorthand, which the gateway
  checks and records as an `INSERT` into the pipeline's run request table of a replicable schema; the library reads the
  request from the log and runs the pipeline in the application. Not needed before the gateway's extension syntax: the
  plain `INSERT` works without it.

* A database provider for a native graph database (openCypher or ISO GQL) would let the graph leave PostgreSQL; until
  then the graph is a view of the tables, answered by each database plugin's SQL (ADR-57).

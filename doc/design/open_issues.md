# Open Issues

| ID | Question | Owner |
|---|---|---|
| none | | |

## Notes for SQL Gateway Composer

* A commit through an instance that just rejoined its instance group (GF-3, 2026-12-22): within about 40 s after a
  stopped instance was started again, while its leader still sent it the log, 3 of about 3000 commits of asynchronous
  transactions were refused with `E-PG-7` (SQLSTATE `0A000`, "A gateway statement and a database statement were sent
  between the same two Syncs"), although the same statements commit at every other time. Reproduced by
  `deployment/rollout-test.sh local`; the client gets an error for a write the rollout should keep.

* Foreign keys through `sgc-jdbc` (GF-2, 2026-12-20): `getImportedKeys`, `getExportedKeys`, and `getCrossReference`
  answer no rows, so a client reading a schema through `DatabaseMetaData` sees no relationships; answer them as
  PostgreSQL's driver does (`CatalogThroughTheGatewayIT#metadataOfForeignKeys`, tagged `pending` until then).

* Asynchronous writes through `sgc-jdbc` (OI-12): route the statements of a WebSocket session as the PostgreSQL
  protocol's are (`StatementForwarderUseCase`), so the `sgc:` markers, the write log, and `W-SGC-96` work with the
  gateway's own driver.
* Untyped parameters through `sgc-jdbc` (OI-13 a): carry a parameter the client binds with `Types.OTHER` as
  `{"type": "OTHER", "value": ...}` and bind it with `setObject(index, value, Types.OTHER)`, which PostgreSQL's driver
  sends without a type, so PostgreSQL infers it from the statement (Apache AGE's `cypher()` needs its parameter map as
  `agtype`).
* Graph writes in the write log (OI-13 b): accept, with the asynchronous marker, one `SELECT * FROM
  ag_catalog.cypher(<graph>, <query>, $1) AS (...)` whose query only creates, merges, sets, or deletes, answered like
  an `INSERT` without a row count; the log applier already replays its parameter untyped. Since its grant snapshots
  (ADR-146 there), such a write also needs a way to decide its grants: `cypher()` is a function of `ag_catalog`, which
  the snapshot refuses with `E-SGC-126`.

* The role of an asynchronous transaction (`record-the-domain-events-of-every-aggregate`, G3): the gateway applies an
  asynchronous transaction later under its own role, so `current_user` in it names the gateway, not the client.
  Which role does the gateway record at intake (its GH-84 records the session role), and can a client read it with the
  outcome of its key? Until then the library writes the client's login into each event row itself.
* The application as configuration data (`research-applying-a-changed-specification-without-redeployment`, question
  7): answered (handoff of SQL Gateway Composer, maintainer, 2026-12-18): a replicable schema of the application, never the gateway's configuration database;
  replicable schemas are the gateway's second phase.
* Multi-tenant administration for the workspace studio (ADR-27, OI-10): an administration API that adds and removes a
  schema configuration and maps an OpenID client's tokens to a database role limited to that schema, without a
  restart, and refuses a statement of one workspace's login on another workspace's schema.

* A policy enforcement point: the gateway could read the ODRL policies the library publishes with the ontology
  (`attach-governance-policies-to-concepts-and-attributes`) and refuse or mask a statement that reads governed data
  without the right grant, the way the book's governance sidecar runs beside a data product (chapter 11).

* A database provider for a native graph database (openCypher or ISO GQL) would let the graph leave PostgreSQL; until
  then the graph is Apache AGE behind the PostgreSQL provider (ADR-7).

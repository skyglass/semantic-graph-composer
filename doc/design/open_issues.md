# Open Issues

| ID | Question | Owner |
|---|---|---|
| OI-13 | Graph statements cannot yet use the gateway as SQL statements do. (a) `sgc-jdbc` sends a string parameter as a JSON string, which the gateway binds as `character varying`; AGE refuses it as `cypher()`'s parameter map, so graph queries need the gateway's PostgreSQL protocol with PostgreSQL's driver. (b) The write log takes only one `INSERT ... VALUES`, `UPDATE`, `DELETE`, or `MERGE` (`E-SGC-93`), so a graph write (`SELECT * FROM cypher(...)`) cannot be asynchronous and is not in the transaction log; its parameters would replay correctly, since the log applier binds them untyped. Both are contract tests of `GeneratedStatementsThroughTheGatewayIT`, which fail when the gateway changes. Proposal: the two notes below for the reference project; until then the library sends graph queries through the PostgreSQL protocol, and graph writes synchronously (`keep-the-graph-in-step-with-committed-aggregates`). | `prove-the-generated-statements-through-a-real-gateway`, `keep-the-graph-in-step-with-committed-aggregates` |

## Notes for SQL Gateway Composer

* Asynchronous writes through `sgc-jdbc` (OI-12): route the statements of a WebSocket session as the PostgreSQL
  protocol's are (`StatementForwarderUseCase`), so the `sgc:` markers, the write log, and `W-SGC-96` work with the
  gateway's own driver.
* Untyped parameters through `sgc-jdbc` (OI-13 a): carry a parameter the client binds with `Types.OTHER` as
  `{"type": "OTHER", "value": ...}` and bind it with `setObject(index, value, Types.OTHER)`, which PostgreSQL's driver
  sends without a type, so PostgreSQL infers it from the statement (Apache AGE's `cypher()` needs its parameter map as
  `agtype`).
* Graph writes in the write log (OI-13 b): accept, with the asynchronous marker, one `SELECT * FROM
  ag_catalog.cypher(<graph>, <query>, $1) AS (...)` whose query only creates, merges, sets, or deletes, answered like
  an `INSERT` without a row count; the log applier already replays its parameter untyped.

* Multi-tenant administration for the workspace studio (ADR-27, OI-10): an administration API that adds and removes a
  schema configuration and maps an OpenID client's tokens to a database role limited to that schema, without a
  restart, and refuses a statement of one workspace's login on another workspace's schema.

* Model version switches (ADR-23, ADR-24, OI-6) need no pause and no new marker: a version removes only elements the
  deployed client no longer uses. The gateway only has to apply buffered asynchronous writes and a migration's DDL in
  the order of its transaction log, which the integration test of
  `switch-a-client-application-to-a-new-model-version-through-the-gateway` proves.

* A policy enforcement point: the gateway could read the ODRL policies the library publishes with the ontology
  (`attach-governance-policies-to-concepts-and-attributes`) and refuse or mask a statement that reads governed data
  without the right grant, the way the book's governance sidecar runs beside a data product (chapter 11).

* A database provider for a native graph database (openCypher or ISO GQL) would let the graph leave PostgreSQL; until
  then the graph is Apache AGE behind the PostgreSQL provider (ADR-7).

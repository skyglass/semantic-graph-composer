# Open Issues

| ID | Question | Owner |
|---|---|---|
| OI-12 | SQL Gateway Composer reads the `sgc:` write markers and buffers asynchronous writes only on its PostgreSQL protocol; its WebSocket protocol, which `sgc-jdbc` speaks, forwards every statement unchanged, so an asynchronous write through `sgc-jdbc` runs synchronously. Proposal: until the reference project routes WebSocket statements too, an application with `@AsynchronousWrites` aggregates connects with PostgreSQL's driver to the gateway's PostgreSQL port, and the library warns at startup when it finds asynchronous aggregates behind an `sgc-jdbc` URL; the note below asks the reference project for the route. | `prove-the-generated-statements-through-a-real-gateway` |

## Notes for SQL Gateway Composer

* Asynchronous writes through `sgc-jdbc` (OI-12): route the statements of a WebSocket session as the PostgreSQL
  protocol's are (`StatementForwarderUseCase`), so the `sgc:` markers, the write log, and `W-SGC-96` work with the
  gateway's own driver; and bind a parameter whose type the client leaves open (`Types.OTHER`) as untyped, so Apache
  AGE's `cypher()` can take its parameter map (RI-6).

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

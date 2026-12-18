# Open Issues

| ID | Question | Owner |
|---|---|---|
| none | | |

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

* A resend that is no resend (`write-aggregates-asynchronously-with-idempotency-keys`, G1): the gateway answers a
  transaction whose idempotency key it has as a resend without comparing its statements. Two instances that change the
  same version of an aggregate send the same key, and the second change is dropped without an error. Refuse a resend
  whose statements or parameters differ from the logged transaction's, with an error code the client can act on.
  The gateway's answer (handoff, 2026-12-17): it refuses a resend with the same key and a different statement digest
  with SQLSTATE 22023. Resolved once `sql-gateway-composer.commit` includes it. At `0a4ef5e` it is not in the gateway's code
  (GH-25); the version guard (ADR-36) catches a stale save whose transaction has a key of its own, such as a booking
  keyed by its new transfer, and only the same-key case waits for this check.

* A lost asynchronous transaction after a committed synchronous one (OI-14, `answer-a-conflicting-asynchronous-save`):
  at `0a4ef5e`, on one session of the PostgreSQL protocol, `BEGIN; SELECT 1; COMMIT` followed by
  `BEGIN; /* sgc: async key='S:x:1' */ INSERT …; COMMIT` answers the second commit without `W-SGC-96` and never
  applies it; after a rolled-back transaction, an autocommit statement, or an asynchronous transaction, the next one
  works. A pooled connection that served a synchronous transaction loses the next asynchronous write without an error.
  The library runs its own synchronous setup (the version guard) in autocommit until this is fixed. Gateway finding
  GF-1; its contract test is `GatewayFindingsIT` (tagged `pending` and `gateway-finding`), which fails at `0a4ef5e`.
* The role of an asynchronous transaction (`record-the-domain-events-of-every-aggregate`, G3): the gateway applies an
  asynchronous transaction later under its own role, so `current_user` in it names the gateway, not the client.
  Which role does the gateway record at intake (its GH-84 records the session role), and can a client read it with the
  outcome of its key? Until then the library writes the client's login into each event row itself.
* The application as configuration data (`research-applying-a-changed-specification-without-redeployment`, question
  7): may a client application keep its deployed configuration (the semantic model, rules, processes, and generated
  statements as versioned rows) in the gateway's configuration database, or should it be a schema of the application
  that the gateway replicates? Which one gives every instance the same version, in log order, with an as-of read?
* Dead letters per schema (ADR-36): to tell a client the outcome of its asynchronous transaction, the library reads
  `<apply schema>.dead_letter` by idempotency key, which needs `SELECT` on the dead letters of every schema. Offer a
  view limited to the schemas a login may write, or an answer channel for the outcome of a key.

* Read your asynchronous writes on the test gateway (`write-aggregates-asynchronously-with-idempotency-keys`, G7): at
  `0a4ef5e`, a read in the session of an asynchronous commit, prepared or simple, on the PostgreSQL protocol of the
  gateway that `@SemanticGraphTest` starts (one instance), returns at once without the commit's rows and without
  `W-SGC-120`. Check that `StatementForwarderUseCase.awaitOwnWrites` sees the session's commit
  (`OwnAsynchronousWrites.committed`) on that path; until then the library's tests wait for the apply. The gateway
  (handoff, 2026-12-17) says GH-80 waits only for statements that name a table of the schema (its backlog 014.7.4.1
  for `cypher()`); the probe's read did name the written table (a count on it), so that is not the whole cause.

* Multi-tenant administration for the workspace studio (ADR-27, OI-10): an administration API that adds and removes a
  schema configuration and maps an OpenID client's tokens to a database role limited to that schema, without a
  restart, and refuses a statement of one workspace's login on another workspace's schema.

* A policy enforcement point: the gateway could read the ODRL policies the library publishes with the ontology
  (`attach-governance-policies-to-concepts-and-attributes`) and refuse or mask a statement that reads governed data
  without the right grant, the way the book's governance sidecar runs beside a data product (chapter 11).

* A database provider for a native graph database (openCypher or ISO GQL) would let the graph leave PostgreSQL; until
  then the graph is Apache AGE behind the PostgreSQL provider (ADR-7).

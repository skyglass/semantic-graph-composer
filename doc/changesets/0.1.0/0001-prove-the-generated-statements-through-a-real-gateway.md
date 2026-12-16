# GH-1 Prove the Generated Statements through a Real Gateway

**Milestone:** OS-1

## Goal

Run the relational schema, the property graph, semantic queries, and Hibernate writes against a real SQL Gateway Composer in front of PostgreSQL with Apache AGE, so every later issue is proven where it will run.

## Design (proposed, to be confirmed with the maintainer)

* Integration tests (`*IT`, Failsafe) start PostgreSQL with Apache AGE and a gateway built from the reference project with Testcontainers, and connect with `sgc-jdbc` (`jdbc:sgc:`), built from the reference project (`./mvnw -pl sgc-jdbc -am install` there).
* A Maven profile `sql-gateway-composer` adds `sgc-jdbc` as a test dependency, so the default build needs no unpublished artifact.
* The `cypher()` parameter map is bound without a type, so PostgreSQL gives it the type `agtype`; values are never written into the query (RI-6, maintainer 2026-12-16). Through `sgc-jdbc` and into the write log, graph statements wait for the reference project (OI-13).
* A transaction that writes an aggregate with asynchronous writes and one without is refused by the library before it sends a statement (RI-5).
* The gateway answers an asynchronous write `INSERT 0 0`: Hibernate's row-count check is off for `@AsynchronousWrites` aggregates only, and `@Version` on them is refused (RI-7).
* Promote ADR-16 to `draft` with an `itest`.
* Gap review (maintainer, 2026-12-16):
  * G1: the gateway runs in the test JVM from `sgc-gateway` and `sgc-jdbc` 0.1.2 of the local Maven repository, as the reference project's own integration tests start it; a separate process from its jar if their dependencies clash.
  * G2: PostgreSQL with Apache AGE from a Dockerfile of the tests, its image tagged by the Dockerfile's hash; the newest PostgreSQL version AGE supports, the mismatch with the gateway's supported version recorded.
  * G3: the gateway's write log uses one instance's directories for the instance group and object storage.
  * G4: an applied asynchronous write is awaited by polling with a timeout, never a fixed sleep.
  * G5: generated passwords for every login; TLS between gateway and database with a test certificate authority.
  * G6: `scripts/testcontainers-env.sh` finds a working Docker API, including the user's podman socket.
  * G7: the test writes the same data into the tables and the graph with the translator's statements; replication of the graph stays with `create-the-property-graph-through-the-gateway`.
  * G8: the integration tests run locally with `./mvnw verify -Psql-gateway-composer`; a CI job comes with the deployment pipeline.
* **Security:** the gateway login of the tests uses a generated password, never one in the repository.

## Dependencies

* none

## Demo Slice (the driving example)

The demo's smallest aggregate is written and read back through a real gateway, with the generated statements visible in the gateway log. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The relational schema of a three-aggregate model applies through the gateway twice without error.
* The graph schema applies through the gateway twice, and a semantic query returns the same rows from SQL and from the graph.
* A Hibernate write of an `@AsynchronousWrites` aggregate is answered by the gateway as an asynchronous write, and is visible after the gateway applied it.
* A transaction that writes an `@AsynchronousWrites` aggregate and an aggregate without it is refused with an `E-SGR` error naming both, before the conflicting statement is sent, and nothing of the transaction reaches the database (maintainer, 2026-12-16); the same transaction sent directly is refused by the gateway with `E-SGC-94`.
* Hibernate accepts the gateway's `INSERT 0 0` for an `@AsynchronousWrites` aggregate, and still checks row counts of every other aggregate.
* An `@AsynchronousWrites` aggregate with a `@Version` attribute is refused at startup with an `E-SGR` error whose mitigation is synchronous writes.

## Tasks

- [x] Add the Testcontainers setup and the `sql-gateway-composer` profile.
- [x] Write the integration tests; record the outcome of RI-6.
- [x] Refuse mixed transactions and `@Version` on asynchronous aggregates; relax the row-count check for them.
- [x] Promote ADR-16.
- [x] Run `./mvnw verify`; record the acceptance evidence.

## Acceptance Evidence

* `GeneratedStatementsThroughTheGatewayIT` (profile `sql-gateway-composer`, gateway built at the reference project's
  commit `303e989`, PostgreSQL 18 with Apache AGE 1.8.0): the relational schema and the graph schema apply twice; a
  semantic query answers the same rows from SQL and the graph; Hibernate's asynchronous write is answered with
  `W-SGC-96` and applied; a mixed transaction is refused with `E-SGR-HIB-2` and nothing of it is applied; the gateway
  refuses a synchronous write in an asynchronous transaction with `E-SGC-94`.
* The scenarios of `gateway-persistence-configurer`: the gateway's answer accepted for asynchronous aggregates only,
  `E-SGR-HIB-1`, `E-SGR-HIB-2`, and `W-SGR-HIB-1`.
* `./mvnw verify -Psql-gateway-composer`: every test passes; the trace finds no defects.

## Trace Targets

* dsn~every-statement-through-sql-gateway-composer~1
* dsn~property-graph-on-postgresql-with-apache-age~1
* dsn~asynchronous-writes-by-the-gateways-leading-marker~1

## Planning Audit

Overall: PASS

Sources read: the issue, the reference project's user guide and gateway code (routing, write markers, the WebSocket protocol, the test support), the open issues, ADR-7, ADR-9, ADR-10, ADR-16.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion has a test or scenario | |
| trace-targets-exist | REQUIRED | PASS | the three dsn items exist and are covered | |
| dependencies-done | REQUIRED | PASS | none | |
| open-questions-resolved | REQUIRED | PASS | OI-1, OI-3, OI-12 resolved (RI-5 to RI-10) | |
| scope-stays-in-bounds | FLAG | PASS | the graph's replication stays with 008 | |
| failure-paths-tested | FLAG | PASS | E-SGR-HIB-1, E-SGR-HIB-2, E-SGC-94, a value that ends the quoted query | |
| one-semantic-model-for-every-store | FLAG | PASS | SQL and graph from one model, same rows | |
| through-the-gateway | FLAG | PASS | every statement of the tests goes through the gateway | |

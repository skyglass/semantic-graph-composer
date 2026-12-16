# Prove the Generated Statements through a Real Gateway

**Milestone:** SG-1

## Goal

Run the relational schema, the property graph, semantic queries, and Hibernate writes against a real SQL Gateway Composer in front of PostgreSQL with Apache AGE, so every later issue is proven where it will run.

## Design (proposed, to be confirmed with the maintainer)

* Integration tests (`*IT`, Failsafe) start PostgreSQL with Apache AGE and a gateway built from the reference project with Testcontainers, and connect with `sgc-jdbc` (`jdbc:sgc:`), built from the reference project (`./mvnw -pl sgc-jdbc -am install` there).
* A Maven profile `sql-gateway-composer` adds `sgc-jdbc` as a test dependency, so the default build needs no unpublished artifact.
* Settle open issues OI-1 (how AGE binds the `cypher()` parameter map through `sgc-jdbc`) and OI-3 (a transaction that writes an asynchronous and a synchronous aggregate), and record what the gateway really does in `doc/design/open_issues.md` or `resolved_issues.md`.
* Promote ADR-16 to `draft` with an `itest`.
* **Security:** the gateway login of the tests uses a generated password, never one in the repository.

## Dependencies

* none

## Demo Slice (the driving example)

The demo's smallest aggregate is written and read back through a real gateway, with the generated statements visible in the gateway log. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The relational schema of a three-aggregate model applies through the gateway twice without error.
* The graph schema applies through the gateway twice, and a semantic query returns the same rows from SQL and from the graph.
* A Hibernate write of an `@AsynchronousWrites` aggregate is answered by the gateway as an asynchronous write, and is visible after the gateway applied it.

## Tasks

- [ ] Add the Testcontainers setup and the `sql-gateway-composer` profile.
- [ ] Write the integration tests and settle OI-1 and OI-3.
- [ ] Promote ADR-16.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* dsn~every-statement-through-sql-gateway-composer~1
* dsn~property-graph-on-postgresql-with-apache-age~1
* dsn~asynchronous-writes-by-the-gateways-leading-marker~1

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

# Create the Property Graph through the Gateway

**Milestone:** OS-2

## Goal

Create and query the property graph of the semantic model in Apache AGE through the gateway, with the parameter binding of `cypher()` settled.

## Design (proposed, to be confirmed with the maintainer)

* `SemanticGraphTemplate.createGraphSchema` applies the AGE statements; `queryGraph` returns `agtype` values converted to Java values.
* The database loads AGE (`shared_preload_libraries` or `session_preload_libraries`); the user guide says how, and a readiness check says when it is missing.
* Settle whether the graph is written through the gateway's log or projected on each database (ADR-18, OI-2).
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

The demo's property graph is created through the gateway, one label per concept. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `graph-schema-translator` pass against the gateway.
* A graph query returns Java values, not `agtype` text.
* A database without AGE refuses `createGraphSchema` with an error that says how to load it.
* Once the gateway binds untyped parameters from `sgc-jdbc` (OI-13 a), graph queries run through `sgc-jdbc` too, and its contract test is turned around; until then they use the gateway's PostgreSQL port.

## Tasks

- [ ] Write the conversion of `agtype`, the readiness check, and the tests.
- [ ] Promote ADR-18 when OI-2 is settled.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~translate-the-semantic-model-into-a-property-graph~1
* dsn~property-graph-is-a-projection-of-the-relational-state~1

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

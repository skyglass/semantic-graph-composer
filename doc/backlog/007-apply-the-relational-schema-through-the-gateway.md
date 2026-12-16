# Apply the Relational Schema through the Gateway

**Milestone:** SG-1

## Goal

Give the client application the generated relational schema as versioned migrations, applied through the gateway, and let Hibernate validate its JPA mapping against them.

## Design (proposed, to be confirmed with the maintainer)

* The processor writes `db/migration/V<n>__semantic_graph.sql` from `RelationalSchemaTranslator`, for Flyway.
* A Hibernate `Integrator` checks at startup that every `@Aggregate` and `@DomainEntity` is a JPA entity whose table and columns match the semantic model, with an `E-SGR-HIB-*` error otherwise.
* An added attribute or relationship is an added migration (expand); a removed one waits for `generate-the-migration-from-the-change-of-the-semantic-model`.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

The demo's relational schema is created through the gateway. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The demo's migrations apply through the gateway on an empty database and on one that has them.
* A JPA entity whose column differs from the semantic model fails the start with an error that names the entity, the column, and the model's attribute.

## Tasks

- [ ] Write the migration writer and the integrator, with tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~persist-aggregates-through-the-gateway-with-hibernate~1
* dsn~concepts-mapped-to-tables-and-link-tables~1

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

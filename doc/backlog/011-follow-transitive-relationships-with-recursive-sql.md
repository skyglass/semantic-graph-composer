# Follow Transitive Relationships with Recursive SQL

**Milestone:** SG-1

## Goal

Translate a semantic query that follows a transitive relationship into recursive SQL with a depth bound, so a database without a graph extension answers it too.

## Design (proposed, to be confirmed with the maintainer)

* `SqlQueryTranslator` emits `WITH RECURSIVE` over the reference column or the link table, with a cycle guard and the depth bound of the query (`SemanticQuery.maxDepth`).
* `E-SGR-TRN-5` remains only for a query without a depth bound; the scenario `follows-a-transitive-relationship-only-in-the-graph` changes accordingly.
* **Security:** none beyond the data source's own login.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

A transitive relationship of the demo (for example a broader concept or an upstream dependency) is followed with recursive SQL. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `transitive-query-translator` pass.
* SQL and graph return the same rows for a transitive query on the demo.

## Tasks

- [ ] Write the recursive translation and its tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~follow-transitive-relationships-with-recursive-sql~1
* dsn~one-semantic-query-two-translations~1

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

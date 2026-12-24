# Query the Semantic Graph from Spring Data Repositories

**Milestone:** none (deferred; was OS-2)

**Status: deferred (maintainer, 2026-12-17), after `give-hibernate-writes-their-idempotency-keys`.** Spring Data JPA
needs a JPA provider, which in practice is Hibernate, and Hibernate is an experiment outside the product in this phase.
The semantic queries themselves stay in the product through `SemanticGraphTemplate` and the library's own repository
(`SemanticGraphRepositories`, GH-19). When the product returns to Hibernate, this issue returns with it; until then a
repository method with a semantic query, if needed, belongs on the library's own repository instead (a new issue,
confirmed with the maintainer).

## Goal

Let a Spring Data JPA repository declare semantic queries as methods, answered from the relational schema or the graph, and checked against the semantic model at startup.

## Design (proposed, to be confirmed with the maintainer)

* An annotation `@SemanticPath(follow = {"placed", "contains"}, select = {...}, store = SQL|GRAPH)` on a repository method, implemented by a repository fragment on `SemanticGraphTemplate`.
* The method's parameters bind the filters by name; the result maps to a projection interface or a record.
* An unknown concept, attribute, or relationship fails the start with an error code.
* **Security:** none beyond the data source's own login.

## Dependencies

* `create-the-property-graph-through-the-gateway`
* `run-an-existing-jpa-application-through-the-gateway-unchanged` (deferred), which brings Spring Data JPA back into the
  product

## Demo Slice (the driving example)

A Spring Data repository of the demo answers one of its competency questions. The example is chosen in `specify-the-driving-example-from-the-book`; until then this slice is written in neutral terms.

## Acceptance Criteria

* The scenarios of `semantic-repository-query-runner` pass.
* Every competency question of the demo is answered by a repository method against its test data, in SQL and in the graph alike.
* A question with neither a starting instance nor a limit is answered page by page, and an optional relationship never
  repeats a row (maintainer, 2026-12-18).
* A question whose patterns share no variable, so that every row of one would pair with every row of the other, is
  refused with an error code naming both patterns; independent patterns are asked as alternatives instead (GC3,
  maintainer, 2026-12-24).

## Tasks

- [ ] Write the fragment, the startup check, and their tests.
- [ ] Run `./mvnw verify`; record the acceptance evidence.

## Trace Targets

* req~query-the-semantic-graph-from-spring-data-repositories~1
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

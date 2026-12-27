# GH-105 Follow Transitive Relationships with Recursive SQL

**Milestone:** OS-2

## Goal

Translate a semantic query that follows a relationship over any number of steps into recursive SQL over the
relational schema, so every database plugin with `WITH RECURSIVE` answers it, without a graph extension (ADR-57).

## Design (proposed, to be confirmed with the maintainer)

* **The reached set (N1, maintainer, 2026-12-27, "confirm all"):** `SqlQueryTranslator` emits `WITH RECURSIVE … UNION` over the identities reached,
  through the link table or the reference column, each identity expanded once, so a cycle ends the recursion; a
  bounded step keeps the identities reached at each depth up to its maximum. Never an enumeration of paths, which grows
  as the degree to the power of the depth (the probe of GH-103:
  `doc/research/sparql-and-cypher-as-query-languages-of-the-semantic-graph.md`, 18,770 accounts over 60,000 payments in
  about 150 ms through the gateway). `E-SGR-TRN-5` is removed: a query without a bound is answered.
* **The length of a step (N3, maintainer, 2026-12-27, "confirm all"; moved from `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`):**
  `SemanticQuery`'s step gets a length, a minimum of 1 and an optional maximum; a step over a relationship the model
  marks transitive has the length one or more by default. A minimum above 1 is refused with an `E-SGR-TRN` error, since
  it counts different ends under path and set semantics.
* **Limits (N4, maintainer, 2026-12-27, "confirm all"; moved from the same issue):** a configured row limit and maximum path length, and a statement
  timeout for a step without a maximum; a query past a limit is refused with its `E-SGR` error and mitigation.
* **Symmetric relationships and tombstones (N5, maintainer, 2026-12-27, "confirm all"):** a symmetric relationship is followed both ways of its link
  table; a path continues through a deleted aggregate (a tombstone), and a deleted aggregate is left out of the answer,
  as for a join (`keep-a-deleted-aggregate-as-a-tombstone`, D6).
* **The scenarios (N6, maintainer, 2026-12-27, "confirm all"):** `transitive-query-translator` is rewritten to the reached set, without a Cypher line;
  `follows-a-transitive-relationship-only-in-the-graph` becomes the SQL answer of the same query, without
  `E-SGR-TRN-5`.
* **Security:** the limits above against a runaway query; filters stay bound parameters.

## Dependencies

* `prove-the-generated-statements-through-a-real-gateway`

## Demo Slice (the driving example)

Money Trail's "every account the money reached from Ada's accounts", over `paidTo` of any length through a cycle,
answered with recursive SQL through the gateway.

## Acceptance Criteria

* The scenarios of `transitive-query-translator` and the changed `semantic-query-translator` scenario pass.
* A query over a step of any length answers the rows worked out by hand, a cycle included, and those of a
  breadth-first search on a generated graph, through the gateway (N2, maintainer, 2026-12-27, "confirm all": no comparison with AGE).
* A bounded step answers the identities reached within its maximum; a minimum above 1 is refused with its `E-SGR-TRN`
  error.
* A query past the row limit, the maximum path length, or the statement timeout is refused with its `E-SGR` error.
* A symmetric relationship is followed both ways; a path continues through a tombstone, and a deleted aggregate is not
  in the answer.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| The scenarios of `transitive-query-translator` and the changed `semantic-query-translator` scenario pass. | `TranslationCucumberTest`: 12 scenarios green, the five new ones red first (4 failures, 1 error) on 2026-12-27. | Verified |
| A step of any length answers the rows worked out by hand, a cycle included, and those of a breadth-first search, through the gateway. | `RecursiveQueriesThroughTheGatewayIT#followsATransitiveRelationshipAnyNumberOfStepsThroughACycle`, `#answersAGeneratedGraphAsABreadthFirstSearchDoes` (2,000 accounts). | Verified |
| A bounded step answers within its maximum; a minimum above 1 is refused with its `E-SGR-TRN` error. | `RecursiveQueriesThroughTheGatewayIT#boundsAPathByItsMaximum`; scenarios `bounds-a-path-by-its-maximum`, `refuses-a-path-that-starts-after-the-first-step`; `QueryPathLengthTest` (E-SGR-TRN-6, -7). | Verified |
| A query past the row limit, the maximum path length, or the statement timeout is refused with its `E-SGR` error. | `RecursiveQueriesThroughTheGatewayIT#refusesAnAnswerOverTheRowLimitAndAPathOverItsLengthLimit` (E-SGR-SPR-34, -33); `QueryLimitsTest#refusesAQueryThatRunsPastTheStatementTimeout` (E-SGR-SPR-35). | Verified |
| A symmetric relationship is followed both ways; a path continues through a tombstone, and a deleted aggregate is not in the answer. | Scenario `follows-a-symmetric-relationship-both-ways`; `RecursiveQueriesThroughTheGatewayIT#followsASymmetricRelationshipBothWays`, `#continuesThroughADeletedAccountAndLeavesItOut`. | Verified |

## Tasks

- [x] Rewrite the two scenarios (N6); write the length of a step, the reached set, the limits, and their tests
      (limits 10,000 rows, 50 steps, 30 s by default, maintainer, 2026-12-27, "confirm all").
- [x] Run the scoped check; record the acceptance evidence.

## Trace Targets

* req~follow-transitive-relationships-with-recursive-sql~1
* dsn~one-semantic-query-two-translations~1
* dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1

## Planning Audit

Overall: PASS

Sources read (pre-merge check of PR #104, 2026-12-27): this changeset, the research report of GH-103 and its probe,
ADR-8, ADR-57, `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`, the scenarios of
`transitive-query-translator` and `semantic-query-translator`, `SqlQueryTranslator`, `QueryPath`, and the tombstone rule
D6 of `keep-a-deleted-aggregate-as-a-tombstone`; gap review N1 to N6 confirmed by the maintainer.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion is proven by a scenario of `req~follow-transitive-relationships-with-recursive-sql~1` or `semantic-query-translator`, or by the gateway test of the reached set. | |
| trace-targets-exist | REQUIRED | PASS | The requirement, ADR-8, and ADR-57 exist. | |
| dependencies-done | REQUIRED | PASS | `prove-the-generated-statements-through-a-real-gateway` is done (GH-1). | |
| open-questions-resolved | REQUIRED | PASS | No open question names this issue. | |
| scope-stays-in-bounds | FLAG | PASS | The length of a step and the limits moved here from 010.0.1, which depends on this issue (N3, N4). | |
| failure-paths-tested | FLAG | PASS | A minimum above 1 and every limit are refused with their errors. | |
| one-semantic-model-for-every-store | FLAG | PASS | The recursion reads only the relational schema of the model. | |
| through-the-gateway | FLAG | PASS | The probe of GH-103 sent the same recursion through `sgc-jdbc` and the gateway. | |

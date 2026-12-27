# Measure Graph Queries against the Quality Goals

**Milestone:** OS-3

## Goal

Know, with numbers, how far graph queries answered by each database plugin's own SQL carry (ADR-57, without Apache
AGE, maintainer, 2026-12-27): the size of graph, the depth of traversal, and the load at which a graph query misses
its quality goal, measured on the driving example's shape through the gateway, so that a change of the translation or
of the database is decided by measurement, never by taste (maintainer, 2026-12-16).

## Design (proposed, to be confirmed with the maintainer)

* **Quality goals first:** add measurable graph scenarios to `doc/design/quality_requirements.md`, for example "a
  three-hop question over 10 million edges answers in p95 under 200 ms at 50 queries per second through the gateway";
  the targets are the maintainer's, drawn from the book and the reference project's load profiles.
* **Data:** a generator of synthetic graphs in the shape of Money Trail (accounts, transfers, counterparties, a
  category hierarchy), seeded and reproducible, at 10^4, 10^5, 10^6, and 10^7 edges; written through the gateway with
  the library's own writes, so the measurement includes the real path.
* **Queries:** the semantic queries the demos ask: one to six hops, a filter on a property, a transitive hierarchy
  (`*1..`), a shortest path, and a fan-out aggregation; each in the openCypher subset (and the SPARQL subset once
  `answer-graph-queries-in-a-subset-of-sparql` is done), translated by each database plugin into its SQL: joins for
  a fixed path, the reached set for a path of any length. A query the plugin refuses is reported as refused, not
  measured.
* **Harness, options:**
  1. *JMH for the library's own cost* (translation, parameter binding) plus *a load driver for end-to-end latency*
     (Gatling or a small Java driver with HdrHistogram), run against `@SemanticGraphTest` with a dataset loaded once
     per run. Recommended: precise per-layer numbers.
  2. *The LDBC Social Network Benchmark's interactive queries*, mapped to the semantic model. Comparable with published
     results, but its schema is not the driving example's.
  3. *pgbench with custom scripts* of the generated SQL and Cypher. Cheapest, but measures only the database.
* **Where it runs:** a workflow `graph-benchmark.yml`, on demand and weekly, on a fixed runner size; the report (p50,
  p95, p99, throughput, the plan of each query with `EXPLAIN`) is uploaded and compared with the previous run, and a
  regression above 20 % is flagged, not failed, until the goals are agreed.
* **Security:** synthetic data only; no production data in a benchmark.

## Dependencies

* `give-client-applications-the-test-kit-of-the-library`
* `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database` (the graph answer is the subset's
  SQL, ADR-57, maintainer, 2026-12-27)

## Demo Slice (the driving example)

Money Trail's "follow the money" question, five hops through transfers, answered at each graph size, with its latency
shown per database plugin.

## Acceptance Criteria

* The quality requirements state the graph goals with measurable scenarios, confirmed by the maintainer.
* One command loads a reproducible dataset of a chosen size through the gateway and runs every benchmark query.
* The report gives p50, p95, p99, and throughput per query and size, with each query's plan.
* The weekly run compares with the previous one and flags a regression above 20 %.
* The result says, per query, up to which size each database plugin's SQL meets its goal (no AGE, maintainer,
  2026-12-27).
* The floor of a small query through the gateway (about 50 ms in the probe of
  `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`, a few ms in the database) is measured and
  explained, and the reached set is measured on the demo's real data (B6, maintainer, 2026-12-27, "confirm all").

## Tasks

- [ ] Agree the graph quality goals; write them into `quality_requirements.md`.
- [ ] Write the dataset generator and the query set.
- [ ] Write the harness and `graph-benchmark.yml`.
- [ ] Run it on every size; record the result and the decision it supports.

## Trace Targets

* dsn~property-graph-on-postgresql-with-apache-age~1
* a new quality requirement for graph queries, added by this issue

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

# PostgreSQL 19 beta 3 probe (UNSUPPORTED, research only)

PostgreSQL 19 beta 3 is the last build of PostgreSQL with SQL/PGQ (`CREATE PROPERTY GRAPH`, `GRAPH_TABLE`): it was
reverted before beta 4, and PostgreSQL 19.0 shipped without it. This image adds Apache AGE's PostgreSQL 19 release
candidate, so one database answers the probe's questions in recursive SQL, in openCypher on AGE, and in SQL/PGQ.

* **For the research only** (`research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`): never used by the
  product, CI, or a deployment; the product's database stays PostgreSQL 18 with AGE 1.8.0.
* **Build on demand:** `scripts/research/build-postgresql-19-beta-probe.sh` (image
  `localhost/semantic-graph-probe-postgresql-19-beta3-age:1`).
* **Run:** the container needs `POSTGRES_PASSWORD` (and optionally `POSTGRES_USER`, `POSTGRES_DB`); give it a
  generated value, never a real one.
* Anything created on a beta carries over to no released PostgreSQL.

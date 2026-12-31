# GH-107 Answer Graph Queries in a Subset of openCypher with the SQL of Each Database

**Milestone:** OS-2

## Goal

Let a client application ask graph questions in a read-only subset of openCypher on any database its plugin supports,
answered by that plugin's own SQL over the tables of the semantic model, without a graph extension in the database;
remove Apache AGE in the same change and move the tests and the deployment to PostgreSQL 19 (ADR-57, maintainer,
2026-12-27: "confirm all"; no release has shipped, so AGE is removed without a deprecation first).

## Design (proposed, to be confirmed with the maintainer)

* **The subset:** the one defined by `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`: `MATCH` a
  path of the ontology's labels and relationships, equality filters with bound parameters, a variable-length step,
  and `RETURN` of attributes; parsed into `SemanticQuery` with an existing openCypher parser.
* **Each plugin's SQL:** joins for a fixed path; a recursive query for a variable-length step, with set semantics and a
  stop at cycles (`follow-transitive-relationships-with-recursive-sql`); each plugin declares the constructs it
  answers, and another construct is refused at build time or at start with an `E-SGR` error naming it.
* **Removed:** `createGraphSchema`, `queryGraph` on AGE, `E-SGR-SPR-32`, `GraphSchemaTranslator`, the AGE query
  translation, the graph scenarios that need AGE, and the AGE images of the test kit and the deployment; ADR-7 becomes
  `rejected`, superseded by ADR-57. Money Trail's "directly or through others" is answered by the recursive SQL.
* **PostgreSQL 19:** the tests stay on PostgreSQL 18 until this issue (maintainer, 2026-12-27); then the test kit's
  database becomes `postgres:19` (with the token validator built for it), and so do the deployment's databases. A
  deployed PostgreSQL 18 is upgraded by the rollout of `roll-out-a-new-version-through-the-gateway` without a pause.
* **Moved to `follow-transitive-relationships-with-recursive-sql` (N3, N4, maintainer, 2026-12-27, "confirm all"):** the length of a step, the reached
  set, and the limits; this issue parses the subset onto them and gives each refusal of the research's openCypher table
  its `E-SGR-TRN` code and mitigation (B1).
* **A path of any length per plugin (B4, maintainer, 2026-12-27, "confirm all"):** each database plugin declares whether it answers it (`WITH RECURSIVE`
  with the set semantics of `UNION`); a plugin that does not refuses it with an `E-SGR` error naming the plugin.
* **Not needed any more:** the untyped parameter map of OI-13 a in the notes for SQL Gateway Composer.
* **openCypher only shown (R2, (maintainer, 2026-12-27, "confirm all")):** `CypherQueryTranslator` and `toCypher` stay only to show a semantic query in
  openCypher (beside its SQL); nothing runs that text, and parsing what it writes gives back the same `SemanticQuery`.
* **One node's attributes (R3, (maintainer, 2026-12-27, "confirm all")):** `RETURN` of attributes of more than one node is refused with an
  `E-SGR-TRN` error and the mitigation to return the attributes of the node the path ends at; `SemanticQuery` is not
  extended here.
* **Literals become parameters (R4, (maintainer, 2026-12-27, "confirm all")):** every literal of the text (`{accountNumber: 'a1'}`,
  `WHERE a.x = 'v'`) becomes a bound parameter of the plugin's SQL; no text of the query is ever written into SQL.
* **Undirected patterns (P2, maintainer, 2026-12-27):** `(a)-[:r]-(b)` of a symmetric relationship is a step of it,
  answered both ways as GH-105 does; on a relationship that is not symmetric it is refused with an `E-SGR-TRN` error
  and the mitigation to name the direction.
* **The same limits (R5, (maintainer, 2026-12-27, "confirm all")):** an openCypher query runs under `QueryLimits` like any semantic query.
* **PostgreSQL 19 proved first (R6, (maintainer, 2026-12-27, "confirm all")):** the gateway is proved on `postgres:19` before the move; when it fails,
  the move goes to its own slice `010.0.1.1` with the finding for the reference project, and AGE is still removed
  here.
* **The parser's place (R7, (maintainer, 2026-12-27, "confirm all")):** the openCypher parser is a dependency of the openCypher language module only,
  never of the core; its licence is recorded and Grype scans it.

## Dependencies

* `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph` (the subset and the probe)
* `follow-transitive-relationships-with-recursive-sql`

## Acceptance Criteria

* A query in the subset answers the rows worked out by hand and those of a breadth-first search on a generated graph,
  also over a variable-length step through a cycle (no comparison with AGE, maintainer, 2026-12-27).
* A construct outside the subset, or one the plugin does not declare, is refused with an `E-SGR` error naming it and
  the plugin.
* Every refusal of the research's openCypher table fails with its `E-SGR-TRN` error and mitigation (B1).
* A plugin that does not declare the path of any length refuses it with an `E-SGR` error naming the plugin (B4).
* Every query goes through the gateway with ordinary bound parameters, also through `sgc-jdbc`.
* A literal in the query text is bound as a parameter; a value such as `a1' OR '1'='1` is answered as data and matches
  nothing (R4).
* `RETURN` of attributes of two nodes is refused with its `E-SGR-TRN` error and mitigation (R3).
* An openCypher query past a limit of `QueryLimits` is refused with the same `E-SGR-SPR` error as a semantic query (R5).
* An undirected pattern answers a symmetric relationship both ways and is refused on any other relationship (P2).
* Parsing the openCypher text `toCypher` writes gives back the same `SemanticQuery` (R2).
* Only the openCypher language module depends on the parser, and Grype passes (R7).
* No code, image, or document of the library names Apache AGE except the changes file, resolved changesets, and ADRs.
* Every test runs on `postgres:19`, and `scripts/local-ci.sh` and the daily build pass.
* (Moved to `move-the-deployment-to-postgresql-19-with-a-short-measured-pause` by the split R6, maintainer, 2026-12-31: a
  deployment on PostgreSQL 18 moves to 19 without a pause, its data unchanged.)

## Tasks

- [x] Prove the gateway on `postgres:19` first; on a failure, split the move into `010.0.1.1` (R6).
- [x] Specify the requirement and its scenarios; name the elements with `naming`.
- [x] Write the parser of the subset, the plugin's translation and its declared constructs, and their tests.
- [x] Remove AGE and its tests; move the images to PostgreSQL 19.
- [x] Promote ADR-57 to `draft` with its evidence and record ADR-7 as superseded; record the acceptance evidence.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| Rows by hand and of a breadth-first search, through a cycle | `RecursiveQueriesThroughTheGatewayIT#answersOpenCypherAsTheSameSemanticQueryThroughTheGateway` (the cycle, by hand) and `#answersAGeneratedGraphAsABreadthFirstSearchDoes` (2,000 accounts, openCypher and the semantic query against a breadth-first search) | met |
| A construct outside the subset, or one the plugin does not declare, refused naming it and the plugin | `scn~translation.opencypher-query-parser-refuses-a-construct-outside-the-subset~1`, `...-refuses-a-path-of-any-length-a-plugin-does-not-declare~1` (`E-SGR-SQL-13` naming "Plain") | met |
| Every refusal of the research's table (B1) | `OpenCypherLanguageTest#refusesWithItsErrorAndNamesWhatItRefuses`: `*2..`, no `DISTINCT`, `OPTIONAL MATCH`, to the left, a whole node, `count`, `ORDER BY`, `SKIP`, `LIMIT`, `CREATE`, `MERGE`, `SET`, `DELETE`, an unknown label and relationship; `WHERE` and literals are answered now, bound as parameters | met |
| A plugin without paths of any length refuses one naming the plugin (B4) | `SqlDatabase.followsPathsOfAnyLength`, `E-SGR-SQL-13`, the scenario above | met |
| Through the gateway with bound parameters, also through `sgc-jdbc` | `RecursiveQueriesThroughTheGatewayIT` on `trail.dataSource()` (`sgc-jdbc`), 7 tests in all three executions | met |
| A literal is bound; `a1' OR '1'='1` is data (R4) | `scn~translation.opencypher-query-parser-binds-a-literal-as-a-parameter~1`; the gateway test's injection answers no row | met |
| Attributes of two nodes refused (R3) | `E-SGR-TRN-10` in the refusal scenario | met |
| The same `QueryLimits` (R5) | `RecursiveQueriesThroughTheGatewayIT#refusesAnAnswerOverTheRowLimitAndAPathOverItsLengthLimit`: `E-SGR-SPR-34` and `-33` for openCypher | met |
| Undirected pattern on a symmetric relationship only (P2) | `...-answers-an-undirected-pattern-of-a-symmetric-relationship~1`, `...-refuses-an-undirected-pattern-of-a-directed-relationship~1`; the gateway test's `coOwnerOf*` | met |
| Parsing `toCypher`'s text gives back the same query (R2) | `SemanticGraphTranslatorTest#parsingTheCypherItShowsGivesBackTheSameQuery` (same resolved path, same SQL) | met |
| Only the openCypher module depends on the parser; Grype passes (R7) | `semantic-graph-opencypher/pom.xml`; the parser, `neo4j-cypher-dsl`, and `apiguardian-api` are Apache-2.0; Grype over the module's 8 runtime jars: no vulnerabilities (2026-12-31) | met |
| No code, image, or document names Apache AGE but the changes file, changesets, and ADRs | none in code, images, the deployment, the guides, or the design; the research of GH-103 and its PostgreSQL 19 beta probe keep it as research | met, research kept |
| Every test on `postgres:19`; `local-ci.sh` and the daily build pass | `GatewayEnvironment.IMAGE`, `TokenValidatorImage` built for 19; `scripts/local-ci.sh --affected`: library 549 tests green, demo green on the targeted recheck (31 Money Trail tests); the daily build runs after the merge | met but the daily build |
| A deployment on PostgreSQL 18 moves to 19 without a pause, its data unchanged | moved to `move-the-deployment-to-postgresql-19-with-a-short-measured-pause` (R6); the deployment's database is plain `postgres:18` until then | moved |

## Trace Targets

* dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1

## Planning Audit

Overall: PASS

Sources read: this issue; ADR-7, ADR-21, ADR-42, ADR-57; `follow-transitive-relationships-with-recursive-sql` (GH-105) and
its code (`PathLength`, the reached set in `SqlQueryTranslator`, `QueryLimits`); the research of GH-103 and its probe;
013.1, 013.1.1, 021.1; the reference project's developer guide (PostgreSQL 18 only); review before merging GH-105
(R1 to R7, maintainer, 2026-12-27).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Every criterion names its scenario's behaviour; ADR-57 is the trace target. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1` is ADR-57. | |
| dependencies-done | REQUIRED | PASS | GH-103 merged; GH-105 merges with this pull request. | |
| open-questions-resolved | REQUIRED | PASS | PostgreSQL 19 on the gateway is the first task, with its split (R6). | |
| scope-stays-in-bounds | FLAG | PASS | Several nodes' attributes refused, not added (R3); named graphs stay with 013.1 (R1). | |
| failure-paths-tested | FLAG | PASS | Refusals of the subset, of a plugin, of the limits, and an injection attempt each have a criterion. | |
| one-semantic-model-for-every-store | FLAG | PASS | The subset parses into `SemanticQuery`; the plugin's SQL answers it. | |
| through-the-gateway | FLAG | PASS | Every query through the gateway, also through `sgc-jdbc`. | |

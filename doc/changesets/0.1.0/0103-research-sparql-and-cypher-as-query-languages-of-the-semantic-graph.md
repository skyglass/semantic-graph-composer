# GH-103 Research SPARQL and Cypher as Query Languages of the Semantic Graph

**Milestone:** OS-2

**Kind:** research (maintainer, 2026-12-20). The result is a report, a probe, a proposed change of ADR-42, and proposed
backlog changes for the maintainer to confirm, not product code.

## Goal

Study SPARQL and Cypher, how other engines support them, and how the library can support them, so that a client
application writes any query in the language it configured, or in a combination of them (maintainer, 2026-12-20), and
every query is still answered from the one semantic model (`constr~one-semantic-model-for-every-store~1`) through the
gateway (`constr~sql-gateway-composer-as-the-database~1`). The vision behind it: semantic and property graphs converge, so every query standard is a pluggable part that is added,
upgraded, or retired as the standards change, without changing the model or the stored data (maintainer, 2026-12-20).
Its answer decides the language of
`declare-semantic-graph-queries-on-the-librarys-own-repositories`, which ADR-42 (`proposed`) set to read-only
openCypher alone, with SPARQL only as a later import and export path.

**Direction (maintainer, 2026-12-27, ADR-57):** graph queries are answered in a read-only subset of openCypher that each
database plugin translates into its own SQL, without Apache AGE. So this research defines that subset and its
refusals, and its probe answers the subset by recursive SQL through the gateway on the existing test kit, without AGE
(maintainer, 2026-12-27: AGE is no baseline any more). The PostgreSQL 19 beta 3 probe image (`semantic-graph-gateway-it/src/test/docker/postgresql-19-beta-probe`) is
an optional extra that compares SQL/PGQ only, built and run on demand.

## Languages to study

* **SPARQL 1.1** (W3C): query, the entailment regimes (RDFS, OWL 2 profiles), property paths (`:knows+`), federation
  (`SERVICE`), `CONSTRUCT` and `DESCRIBE`; and **SPARQL-star** with **RDF-star**: statements about statements, the
  RDF form of facts on a relationship, still a W3C draft.
* **openCypher** and **ISO GQL** (ISO/IEC 39075): pattern matching over labelled property graphs, variable-length paths,
  properties on relationships; the openCypher Technology Compatibility Kit.
* **SQL/PGQ** (ISO SQL:2023 part 16): property-graph patterns inside SQL (`GRAPH_TABLE`), so one statement combines
  graph patterns and relational tables.
* For comparison only: Gremlin (Apache TinkerPop), a traversal language rather than a declarative one.

## Engines to study

* **SPARQL:** Apache Jena and Fuseki, Eclipse RDF4J, GraphDB, Stardog, AllegroGraph, Virtuoso, Amazon Neptune;
  SPARQL over relational databases without copying the data (Ontop, R2RML and OBDA mappings), the closest match to a
  library whose state is relational.
* **Cypher and GQL:** Apache AGE (openCypher compiled to PostgreSQL query plans), Neo4j, Memgraph, Kùzu, Amazon Neptune
  (openCypher and SPARQL over separate models).
* **SQL/PGQ:** Oracle Database 23ai, PostgreSQL's ongoing SQL/PGQ work, DuckDB's DuckPGQ.
* **Several languages over one store:** engines that answer more than one language, and how they keep one data model
  (Neptune, Stardog's virtual graphs, AGE beside SQL).

## Research questions

1. **What each language can say over this model.** Map each language's constructs onto the semantic model and its
   `QueryPath` (ADR-8): concepts, relationships with their direction and cardinality, attributes, the taxonomy, inverse,
   symmetric, and transitive relationships, relationships that carry their own facts (property on an edge, RDF-star
   statement, or reified node), tombstones, and history (`as of`). List what one language says that the others cannot.
2. **Translation or native execution.** For each engine: does it translate the language into another engine's plan
   (AGE into PostgreSQL plans, Ontop into SQL), or execute it natively? Which constructs lose their efficiency in
   translation (variable-length paths, property paths, entailment)? Compare with `follow-transitive-relationships-with-recursive-sql`.
3. **One intermediate form.** Can every supported language be parsed into the one `SemanticQuery`, extended where
   needed, so the existing translators (SQL, openCypher on AGE, the analytical database) answer every language
   interchangeably? Or does a language need its own path? Name the constructs each choice refuses.
4. **Configured or combined.** How an application chooses its language: per application, per repository, per query
   (`@SemanticGraphQuery(language = …)`). What "combined" means and which form fits: a query in one language with a
   sub-query in another, SQL/PGQ-style graph patterns inside SQL, or SPARQL `SERVICE` across stores. Which combinations
   stay checkable at start against the model.
5. **Names and identity.** SPARQL names things by IRI, Cypher by label and property; how both map to the ontology's own
   names and its OWL IRIs, and how a query stays readable in the words of the domain.
6. **Reasoning.** Which entailment a SPARQL query may expect (subclass, inverse, transitive, `owl:sameAs`), which the
   library already materializes or translates, and which it must refuse with its reason.
7. **A pluggable language.** Whether a query language becomes a plugin beside the SQL dialect plugins
   (`load-the-sql-generation-of-each-database-as-a-plugin`): a parser SPI into `SemanticQuery`, its conformance
   tests (the W3C SPARQL test suites, the openCypher TCK), and what a third-party language must supply.
8. **A native traversal operator per database (maintainer, 2026-12-20).** Which database answers a deep path natively (Apache AGE's
   variable-length operator) and which only emulates it level by level, reported by each database plugin per construct;
   on PostgreSQL, measure the forms of recursive SQL against each other on the probe's transitive path, without AGE
   (maintainer, 2026-12-27: "I dont think we need comparisons with postgresql age").
9. **Through the gateway.** Every translated statement is a read through the gateway; long reads go as the gateway's
   long reads (`declare-semantic-graph-queries-on-the-librarys-own-repositories`, "How to send a long read"). Does any
   language need a statement the gateway does not route?
10. **Security.** Read-only enforcement in every language (SPARQL `UPDATE`, Cypher writes, `SERVICE` to an outside
    endpoint), bound parameters only, and limits on path length and result size against runaway queries.
11. **Cost and fit.** Parser and library choices per language (licence, size, maintenance), what a developer already
    knows, and the cost of keeping several languages equal over time.

## SPARQL constructs to map (maintainer, 2026-12-20)

Each one gets its place in the report: answered through `SemanticQuery`, answered another way, or refused with its
reason.

* **Property paths:** sequence `/`, zero or more `*`, one or more `+`, optional `?`, alternative `|`, inverse `^`,
  and negation `!`. A path binds only its ends: the edges between them are lost, unlike a named path in Cypher
  (`p = (a)-[:knows*]->(b)`). Compare a path over a transitive relationship with what the model already knows is
  transitive, and with `follow-transitive-relationships-with-recursive-sql`.
* **`OPTIONAL`:** each optional attribute needs its own `OPTIONAL` (one with two triples binds only when both exist),
  like `OPTIONAL MATCH` and a `LEFT JOIN` per attribute.
* **`FILTER NOT EXISTS` and counting with `GROUP BY`:** closed-world questions ("every person with no social
  relationship") over an ontology that reasons in an open world. Decide which world each language answers in, and
  that a missing fact is answered as absent, never inferred false.
* **`DISTINCT`, `ORDER BY`, `LIMIT`, aggregates:** their match in SQL and Cypher.
* **`CONSTRUCT` and `DESCRIBE`:** read-only graph results, for example an export of a slice of the model as Turtle.
  `INSERT` and `DELETE` are writes and are refused, like Cypher's writes.
* **`SERVICE`:** federation with an outside endpoint, refused by default (security), or allowed per configured
  endpoint; virtual services such as label lookup in the preferred language (`describe-concepts-with-synonyms-in-several-languages`).
* **The model as triples:** classes, relationships, rules, and shapes are themselves triples, so one SPARQL query reads
  the metadata and the data alike; compare with the metadata model in
  `declare-semantic-graph-queries-on-the-librarys-own-repositories`.
* **Rules as queries:** a rule written as "if these facts, then that fact" (`derive-relationships-by-rules`) can be
  compiled into a SPARQL `CONSTRUCT`, an SQL `SELECT`, or a Cypher pattern; check that every language answers it the
  same.
* **Names in a query:** prefixes and readable IRIs (`:has_parent`, never an opaque code), so a query stays
  self-describing; opaque IRIs only for individuals, generated from their identity.
* **Facts on a relationship:** RDF-star and SPARQL-star annotate a statement; OWL does not reason over those
  annotations, so the facts stay queryable while the reasoning stays on the plain relationship.

## Probe

On the demo's model: the same three questions in SPARQL, openCypher, and SQL/PGQ (a lookup, a two-hop pattern, and a
transitive path), each parsed into `SemanticQuery` where possible and answered by joins and recursive SQL through the
gateway on the existing test kit, without AGE; the rows compared with ones worked out by hand, a cycle included, the
refused constructs listed, the times measured.

## Dependencies

* none (reads the existing `SemanticQuery`, `QueryPath`, and the translators of ADR-5 to ADR-8)

## Acceptance Criteria

* A report answers every research question with its evidence, the probe's rows and times, and the constructs each
  language loses or refuses.
* A proposed change of ADR-42: the languages the library supports, how an application configures or combines them, and
  the options weighed.
* Proposed backlog changes for `declare-semantic-graph-queries-on-the-librarys-own-repositories` and for any new issue,
  confirmed by the maintainer before they are applied.
* The subset of ADR-57: every openCypher construct listed as answered, answered another way, or refused, with the
  `E-SGR` error of each refusal; the probe's recursive SQL answers the rows worked out by hand, a cycle included, with
  its times (maintainer, 2026-12-27).

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A report answers every research question with its evidence, the probe's rows and times, and the constructs each language loses or refuses. | `doc/research/sparql-and-cypher-as-query-languages-of-the-semantic-graph.md`, sections 1 to 5; `QueryLanguagesProbeIT` (on demand, `-Dsemantic-graph.probe=true`), green on 2026-12-27. | Verified |
| A proposed change of ADR-42: the languages, how an application configures or combines them, and the options weighed. | Report section 6; applied to ADR-42 after the maintainer's "confirm all" (2026-12-27), still `proposed`. | Verified |
| Proposed backlog changes, confirmed before they are applied. | Report section 7, B1 to B6; applied to 010.0.1, 010.0.3 (new), 010.1, 011.1.3, and 021; `resolved_issues.md`. | Verified |
| The subset of ADR-57: every openCypher construct answered, answered another way, or refused, with its refusal; the recursive SQL answers the rows worked out by hand, a cycle included, with its times. | Report section 3 (the refusals as the probe's messages; their `E-SGR-TRN` codes are B1 of 010.0.1); section 1 (rows by hand, a breadth-first search on 20,000 accounts, times). | Verified |

## Tasks

- [x] Study the languages and engines; write the report
      (`doc/research/sparql-and-cypher-as-query-languages-of-the-semantic-graph.md`).
- [x] Run the probe on the money trail's model through the gateway (`QueryLanguagesProbeIT`, on demand).
- [x] Propose the change of ADR-42 and the backlog changes; apply what the maintainer confirms (maintainer,
      2026-12-27, "confirm all": ADR-42 changed, B1 to B6 applied).

## Trace Targets

* dsn~semantic-graph-query-language-over-the-ontologys-names~1
* dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1

## Planning Audit

Overall: PASS

Sources read (pre-merge check of PR #102, 2026-12-27): this changeset, ADR-5 to ADR-8, ADR-18, ADR-42 (proposed),
`declare-semantic-graph-queries-on-the-librarys-own-repositories`, the translation context's model and its
graph scenarios (`graph-schema-translator`, `graph-schema-creator`), `open_issues.md` (OI-13 a, untyped parameters
through `sgc-jdbc`), and the plan, in which this issue goes first while the maintainer runs
`provision-a-workspace-for-every-registered-account`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | A research: the report, the proposed change of ADR-42, and the proposed backlog changes are its evidence. | |
| trace-targets-exist | REQUIRED | PASS | `dsn~semantic-graph-query-language-over-the-ontologys-names~1` (ADR-42) exists. | |
| dependencies-done | REQUIRED | PASS | None; `SemanticQuery`, the SQL and AGE translators, and the graph through the gateway (GH-101) are done. | |
| open-questions-resolved | REQUIRED | PASS | No open question names this issue. | |
| scope-stays-in-bounds | FLAG | PASS | Question 8 measures only the databases this project has plugins for (maintainer, 2026-12-27). | |
| failure-paths-tested | FLAG | PASS | The probe lists the constructs each language refuses, and question 10 the refused writes and limits. | |
| one-semantic-model-for-every-store | FLAG | PASS | Every language is parsed into the one `SemanticQuery` or refused (question 3). | |
| through-the-gateway | FLAG | PASS | The probe's recursive SQL goes through `sgc-jdbc` with positional parameters; no AGE query is sent (maintainer, 2026-12-27). | |

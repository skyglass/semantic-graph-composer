# Research: SPARQL and Cypher as Query Languages of the Semantic Graph

Report of `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph` (backlog 010.0, PR #104), 2026-12-27.
It answers the issue's research questions, maps the SPARQL constructs, defines the openCypher subset of ADR-57, and
proposes a change of ADR-42 and backlog changes, which wait for the maintainer.

**Decision wanted:** confirm the proposed ADR-42 text (section 6) and the backlog changes B1 to B6 (section 7).

**Scope:** read-only graph queries over the one semantic model, answered by each database's own SQL through the
gateway (ADR-57). Not in scope: Apache AGE (maintainer, 2026-12-27: "this will not change my decision to discard age"),
writes in any graph language, a native graph database.

Kinds of statement below: **[measured]** by the probe, **[repo]** a fact of this repository, **[standard]** a claim of a
published standard, **[inference]** my reasoning, **[proposal]** waiting for the maintainer.

## 1. The probe

`semantic-graph-gateway-it/src/test/java/net/skycomposer/semanticgraph/gateway/research/`, run on demand only:

```shell
./mvnw verify -pl semantic-graph-gateway-it -Psql-gateway-composer -Dit.test=QueryLanguagesProbeIT \
    -Dsemantic-graph.probe=true -Dfailsafe.failIfNoSpecifiedTests=false
```

* **Model:** the money trail's shape: `Customer` `owns` many `Account`, `Account` `paidTo` many `Account` (transitive),
  stored by the library's own relational schema (link tables `customer_owns`, `account_paid_to`).
* **Path:** openCypher (a test-scope openCypher parser) and SPARQL 1.1 (a test-scope SPARQL parser) are each parsed into
  one `GraphPattern` (start concept, equality filters, a path of steps with a length, the selected attributes), resolved
  against the semantic model by one `PatternResolver`; `RecursiveSql` translates it into one PostgreSQL statement sent
  through `sgc-jdbc` and the gateway.
* **Two forms of recursion:**
  * *reached set*: `WITH RECURSIVE … UNION`; each identity is expanded once, so a cycle ends the recursion; only
    SQL:1999 recursion and joins;
  * *every path*: `UNION ALL` with the SQL:2016 `CYCLE` clause, the way an engine enumerates matches before `DISTINCT`.

### Rows worked out by hand [measured]

Ada owns a1 and a2; a1 → a3 → a4 → a1 is a cycle, a4 → a5 leaves it, a2 → a6; Bob's a7 pays into the cycle.

| Question | openCypher | SPARQL | Rows = expected |
|---|---|---|---|
| lookup | `MATCH (c:Customer {fullName: $name}) RETURN DISTINCT c.customerId` | `SELECT DISTINCT ?id WHERE { ?c a :Customer ; :fullName "…" ; :customerId ?id }` | 1 |
| two hops | `…-[:owns]->(a:Account)-[:paidTo]->(b:Account) RETURN DISTINCT b.accountNumber` | `… :owns ?a . ?a :paidTo ?b . ?b :accountNumber ?n` | 2 (a3, a6) |
| any number of hops | `…-[:paidTo*]->(b:Account)…` | `… ?a :paidTo+ ?b …` | 5 (a1, a3, a4, a5, a6) |
| one or two hops | `…-[:paidTo*1..2]->(b:Account)…` | none in SPARQL 1.1 | 3 (a3, a4, a6) |

Both languages gave the equal `GraphPattern` for every question, and both forms of recursion gave the expected rows,
a1 included (reached again through the cycle).

### A generated graph [measured]

20,000 accounts, 60,000 payments (3 random targets each, seed 42, so cycles everywhere); the customer owns 3 accounts.
Every answer equals a breadth-first search in Java. Median of 5 runs through the gateway after a warm-up, on a laptop,
PostgreSQL 18 of the test kit:

| Path | Rows | Reached set (ms) | Every path (ms) |
|---|---|---|---|
| `-[:paidTo*1..2]->` | 36 | 55 | 49 |
| `-[:paidTo*1..4]->` | 353 | 54 | 57 |
| `-[:paidTo*1..6]->` | 2,889 | 75 | 74 |
| `-[:paidTo*1..8]->` | 13,050 | 151 | 208 |
| `-[:paidTo*]->` | 18,770 | 148 | not run: 3^depth paths |

* The plan of the unbounded reached set: 14 iterations of a hash join of the work table with `account_paid_to`, 144 ms
  in the database, 148 ms through the gateway. The seed uses the link table's primary key.
* **[inference]** About 50 ms is a floor of every query through the gateway here, even of 36 rows: the database's share
  is a few ms. Not explained yet; to be measured by `measure-graph-queries-against-the-quality-goals` (B6).
* **[inference]** The reached set is the form to generate: it is bounded by the number of identities, never by the
  number of paths, and its shape is standard SQL every `WITH RECURSIVE` database has. *Every path* is only as fast while
  the paths are few, and it never ends without a bound.

## 2. Answers to the research questions

1. **What each language can say over this model.** Concepts are labels (openCypher) or `rdf:type` classes (SPARQL);
   relationships are relationship types or properties with an object; attributes are properties or properties with a
   literal. The taxonomy, inverse, and symmetric relationships are model facts the translation applies (a SPARQL
   `^:paidTo` or an openCypher `<-[:paidTo]-` reads the same link table the other way). Only openCypher says a path
   of *bounded* length (`*1..2`) and binds a named path; only SPARQL names its terms by IRI and reads the model's own
   triples (classes, rules) in the same query. Facts on a relationship: openCypher has relationship properties;
   SPARQL needs reification or RDF 1.2 triple terms **[standard]** (RDF 1.2 is at Candidate Recommendation, 2026-04).
   History (`as of`) is in neither language and stays in the semantic query.
2. **Translation or native execution.** Every engine without its own storage translates: a relational-to-SPARQL
   mapping engine into SQL, a graph extension into its database's plans. The construct that loses efficiency is the
   path of any length: a naive translation enumerates paths (*every path* above); a set of reached identities does
   not. **[measured]** This is why ADR-57 generates the reached set.
3. **One intermediate form.** Yes, for the subset: both parsers produce the same pattern, and `SemanticQuery` needs
   only a length on a step (minimum 1, an optional maximum) to carry it. What the choice refuses is listed in
   sections 3 and 4.
4. **Configured or combined.** **[proposal]** One language per query, chosen per application with a list of allowed
   languages and per declared query (`@SemanticGraphQuery(language = …)`); "combined" means an application uses
   several languages over one model, never one query mixing them. A query inside another language (SQL/PGQ's
   `GRAPH_TABLE` in SQL, SPARQL's `SERVICE`) is refused: neither stays checkable at start.
5. **Names and identity.** A SPARQL IRI is the model's namespace plus the concept's, relationship's, or attribute's
   name (`urn:semantic-graph:…#paidTo`); an openCypher type is the relationship's name (`paidTo`) or its edge label
   (`PAID_TO`). The probe accepts both and refuses any other IRI, so a query stays in the words of the domain.
6. **Reasoning.** The subset answers what the model makes explicit: subclass through the taxonomy, inverse and
   symmetric through the link table read both ways, transitive through `+` or `*`. It does not expect entailment
   beyond that: `owl:sameAs` and open-world inference are refused, and a missing fact is answered as absent.
7. **A pluggable language.** **[proposal]** A query-language plugin parses text into `SemanticQuery` and nothing else;
   the database plugin keeps the SQL. Its conformance tests are the constructs of sections 3 and 4, each answered or
   refused; the openCypher and SPARQL standards' own test suites cover far more than the subset, so only their read
   cases that fall into it are taken.
8. **A deep path per database.** On PostgreSQL the reached set answers 18,770 accounts over 60,000 payments in about
   150 ms through the gateway **[measured]**. Each database plugin reports per construct whether it has
   `WITH RECURSIVE`, the `CYCLE` clause, and the set semantics of `UNION` in recursion; a database without them
   refuses the path of any length with an `E-SGR` error **[proposal]**.
9. **Through the gateway.** Every probe statement was a read through `sgc-jdbc` and the gateway, `WITH RECURSIVE`
   and `CYCLE` included, with positional parameters **[measured]**. No language needs a statement the gateway does
   not route.
10. **Security.** Writes are refused by both parsers (`CREATE` in openCypher; SPARQL Update is a different grammar
    the query parser does not accept), filters are bound parameters in openCypher; SPARQL literals become bound
    parameters in the translation, never SQL text **[measured]**. `SERVICE` is refused. **[proposal]** A configured
    limit on rows and on the maximum of a bounded path, and a statement timeout for the path of any length.
11. **Cost and fit.** Both parsers are Apache-2.0 jars on Maven Central, test scope in the probe; the product would
    take them as optional dependencies of their language plugins. openCypher is what a graph developer knows; SPARQL is
    what an RDF developer knows. Keeping two languages equal costs one parser adapter each and the shared conformance
    list; the SQL is shared.

## 3. The openCypher subset of ADR-57 [measured]

| Construct | Answered | Refusal |
|---|---|---|
| one `MATCH` of named nodes with one label each | yes | |
| inline map of parameters on the start node `{fullName: $name}` | yes | |
| relationship to the right with one type `-[:paidTo]->` | yes | |
| variable length `*`, `*1..`, `*1..n` | yes, as the reached set | |
| `*m..` with m > 1 | no | "A path of the subset starts at one hop: *2.. counts different ends under path and set semantics." |
| `RETURN DISTINCT` of the last node's properties | yes | |
| `RETURN` without `DISTINCT` | no | "The subset answers sets: write RETURN DISTINCT." |
| `OPTIONAL MATCH` | no | "The subset does not answer OPTIONAL MATCH." |
| `WHERE` | no, for now | "The subset does not answer Where." (the inline map says the same equality) |
| a literal in a filter | no | "A property of the subset is compared with a parameter, not StringLiteral." |
| a relationship to the left | no, for now | "A relationship of the subset points to the right." |
| a whole node returned | no | "The subset returns properties, not whole nodes." |
| an aggregate (`count`) | no | "The subset does not answer FunctionInvocation." |
| `ORDER BY`, `SKIP`, `LIMIT` | no, for now | "The subset does not answer Order." |
| a write (`CREATE`, `MERGE`, `SET`, `DELETE`) | no | "The subset does not answer Create." |
| an unknown label or relationship | no | "No stored concept 'Client'." / "'Customer' has no relationship 'sent'." |

In the product each refusal becomes an `E-SGR-TRN` error with its mitigation (ADR-15), in
`answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`.

## 4. SPARQL constructs [measured where the probe ran them]

| Construct | Place |
|---|---|
| `SELECT DISTINCT` over one basic graph pattern of the ontology's IRIs | answered through the semantic query |
| `rdf:type` of the start, literal values of the start's attributes | answered: the start and its filters |
| sequence `/` and chained triples | answered: steps |
| one or more `+` of one relationship | answered: the reached set |
| zero or more `*`, optional `?` | refused for now: they bind the start itself as an end; answerable later as the reached set plus the start |
| inverse `^`, alternative `\|`, negation `!` | refused for now; `^` is the link table read the other way, a candidate for the subset |
| `OPTIONAL`, `FILTER`, `FILTER NOT EXISTS`, `UNION`, `MINUS`, `BIND`, subqueries | refused: one basic graph pattern only |
| `SELECT` without `DISTINCT`, `ORDER BY`, `LIMIT`, `GROUP BY`, aggregates | refused |
| a branch (two relationships from one variable) | refused: one path |
| an IRI outside the ontology | refused |
| `CONSTRUCT`, `DESCRIBE` | not in the probe; candidates for a read-only export of a slice as Turtle |
| `INSERT`, `DELETE` (SPARQL Update) | refused: not a query |
| `SERVICE` | refused (security) |
| the model as triples | not in the probe; the model's classes and rules are queryable only from its OWL file today |
| rules as queries | not in the probe; a rule's "if these facts" part is a basic graph pattern of the subset |
| facts on a relationship (triple terms) | refused until RDF 1.2 and SPARQL 1.2 are recommendations |
| SPARQL's path semantics | **[standard]** an arbitrary-length path matches as a set of ends, the same as the reached set |

## 5. SQL/PGQ on paper

SQL/PGQ (SQL:2023 part 16) writes the same pattern as `GRAPH_TABLE (g MATCH (c IS Customer)-[IS owns]->(a)…
COLUMNS (…))`, so its read part maps onto the same pattern. PostgreSQL committed it in March 2026 and reverted it on
2026-09-07 (beta 3 has it, beta 4 and 19.0 do not) **[repo: checked in the PostgreSQL sources]**. So it is no target
now; it fits as a third language plugin once a database the library supports ships it, and the optional beta 3 probe
image stays on demand only.

## 6. Proposed change of ADR-42 [proposal]

> **ADR-42: Declared queries in read-only graph query languages over the ontology's names**
>
> A client application reads its data with queries in the words of its ontology, never in raw SQL (maintainer,
> 2026-12-19). The library answers each query language as a plugin that parses it into the one `SemanticQuery`:
> first the read-only openCypher subset of ADR-57, then the same subset in SPARQL (`SELECT DISTINCT` over one basic
> graph pattern of the ontology's own IRIs, one-or-more paths); SQL/PGQ when a supported database ships it. An
> application lists the languages it allows, and a declared query names its language; one query is in one language,
> never a mix. Each database plugin answers every language with its own SQL (ADR-57). Writes, `SERVICE`, and
> constructs outside the subset are refused with an `E-SGR` error. Options weighed: openCypher alone (simplest, but
> leaves out the RDF developers the ontology already speaks to); SPARQL alone (fits the OWL output, but not a property
> graph developer); several languages with their own execution paths (each needs its own translator per database);
> one subset parsed from several languages (chosen: the probe of 010.0 answered the same rows from both languages
> through one translation). Enforced by `declare-semantic-graph-queries-on-the-librarys-own-repositories`.

## 7. Proposed backlog changes [proposal]

* **B1** `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database` (010.0.1): generate the
  reached set, a bounded step with its depth; refuse `*m..` with m > 1; give each refusal of section 3 its
  `E-SGR-TRN` code; add a length to `SemanticQuery`'s step.
* **B2** a new issue 010.0.3 `answer-graph-queries-in-a-subset-of-sparql` after 010.0.1: the SPARQL parser plugin of
  section 4, onto the same `SemanticQuery`.
* **B3** `declare-semantic-graph-queries-on-the-librarys-own-repositories`: the allowed languages per application and
  `language` per declared query, as in ADR-42 above.
* **B4** `load-the-sql-generation-of-each-database-as-a-plugin` (011.1): each database plugin reports per construct
  whether it answers the path of any length (`WITH RECURSIVE` with set semantics), and refuses it otherwise.
* **B5** 010.0.1: a configured row limit and maximum path length, and a statement timeout for a path of any length.
* **B6** `measure-graph-queries-against-the-quality-goals` (021): measure the about 50 ms floor of a small query
  through the gateway seen by the probe, and the reached set on the demo's real data.

## Sources

* The probe of this report and its plan output (above), 2026-12-27.
* The SPARQL 1.1 Query Language recommendation (property paths, arbitrary-length paths as sets of ends); the openCypher
  9 reference (variable-length relationships); ISO/IEC 39075:2024 (GQL); ISO/IEC 9075-16:2023 (SQL/PGQ); RDF 1.2
  Concepts, Candidate Recommendation of 2026-04-07.
* The PostgreSQL sources: `GRAPH_TABLE` in the grammar of REL_19_BETA3, absent from REL_19_BETA4 and REL_19_0.
* Limits: one laptop, one generated graph shape (3 random targets each), PostgreSQL 18 only; times include the gateway.

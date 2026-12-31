# Resolved Issues

| ID | Decision | Where |
|---|---|---|
| RI-2 | OI-8: the workspace studio's code lives in new modules of this repository, so it shares one trace and uses the library as its own first product (maintainer, 2026-12-16). | `provision-a-workspace-for-every-registered-account`, ADR-1 |
| RI-3 | OI-9: every push to a workspace's default branch that passes the standard checks deploys; release tags are not required (maintainer, 2026-12-16). | `connect-a-github-repository-to-a-workspace`, blueprint section 8 |
| RI-4 | OI-11: the first cluster is k3s on one EC2 host, deployed by the safe pipeline; a managed cluster follows when one host is not enough (maintainer, 2026-12-16). | ADR-26 |
| RI-5 | OI-3: the gateway makes a transaction asynchronous with its first write and refuses a later `/* sgc: sync */` write in it (`E-SGC-94`), and an asynchronous transaction writes one schema only (`E-SGC-110`). The library refuses, before it sends a statement, a transaction that writes an aggregate with asynchronous writes and one without, with an `E-SGR` error naming both and the mitigation to write them in separate transactions (maintainer, 2026-12-16). | `prove-the-generated-statements-through-a-real-gateway` |
| RI-6 | OI-1: the values of a graph query stay parameters, as in SQL: the translator names them `$p0`, `$p1`, ... in the Cypher and binds them as one map, `cypher()`'s third argument, without a type, so PostgreSQL gives it AGE's type `agtype` (a cast is refused: "third argument of cypher function must be a parameter"). The gateway's log applier replays a logged write's parameters untyped (`PREPARE` and `EXECUTE`), so the map survives the transaction log. Proven through the gateway's PostgreSQL protocol; through `sgc-jdbc` and into the write log it waits for the reference project (OI-13) (maintainer, 2026-12-16: no values written into the query). | `AgeQueryTranslator`, `SemanticGraphTemplate` |
| RI-7 | An asynchronous write is answered `INSERT 0 0`; Hibernate's row-count check is off for `@AsynchronousWrites` aggregates only, and `@Version` on such an aggregate is refused with an `E-SGR` error whose mitigation is synchronous writes (maintainer, 2026-12-16). | `prove-the-generated-statements-through-a-real-gateway` |
| RI-8 | Apache AGE creates a graph's tables with operator classes of `ag_catalog`, so the session that creates the graph needs `ag_catalog` on its search path; the DBA sets it for the application's role (`ALTER ROLE ... SET search_path = <schema>, ag_catalog, public`). Found by GH-1. | user guide, "Apache AGE" |
| RI-9 | G2: Apache AGE 1.8.0 has an image for PostgreSQL 18, the version the gateway supports, so the tests run the same PostgreSQL version as the reference project; no mismatch. | `GatewayEnvironment` |
| RI-10 | OI-12: the gateway reads the `sgc:` markers only on its PostgreSQL protocol, not on the WebSocket protocol of `sgc-jdbc`. Until the reference project routes WebSocket statements too, an application with `@AsynchronousWrites` aggregates connects with PostgreSQL's driver to the gateway's PostgreSQL port, and the library warns at startup when it finds them behind an `sgc-jdbc` URL (`W-SGR-HIB-1`); the note for SQL Gateway Composer asks for the route (maintainer, 2026-12-16). | `SemanticGraphHibernateProperties`, user guide |
| RI-1 | Annotation processor options cannot contain hyphens; the options are `semanticgraph.namespace` and `semanticgraph.prefix`. | `SemanticModelProcessor` |
| RI-2 | OI-6 proven: at `0a4ef5e` the gateway applies a client's buffered asynchronous writes before another client's migration DDL, so a breaking release drops a column while the previous release writes, each write applied once; Flyway's lock holds through the gateway, so clients that start together migrate once. | `switch-a-client-application-to-a-new-model-version-through-the-gateway` |
| RI-11 | G1, a resend that is no resend: since the pin `7d81688` the gateway refuses a different transaction under an idempotency key it already holds at `COMMIT` (`E-SGC-131`, `22023`); the library answers `E-SGR-SPR-12`, from the repository or `SemanticGraphTransactionManager` (maintainer, 2026-12-18: "confirm a"). | `pin-the-gateway-that-refuses-a-different-resend`, ADR-36 |
| RI-12 | OI-14, GF-1: the gateway at `7d81688` keeps a session's asynchronous transaction after a committed synchronous one; `GatewayFindingsIT` passes without `pending`, and the version guard no longer needs autocommit. | `pin-the-gateway-that-refuses-a-different-resend`, ADR-36 |
| RI-13 | G7, reading your asynchronous writes: at the gateway `7d81688` a read in the session of an asynchronous commit, simple or prepared, waits for its apply (a probe, 10 of 10 each); the library's tests read their own session's writes without waiting. | `refuse-a-save-that-changes-no-row` |
| RI-14 | Dead letters per schema: the gateway answers the outcome of a key with `SHOW GATEWAY OUTCOME` to the login that wrote it, without a grant on its dead letters; the library reads it there and deprecates `deadLetters(table)`. | `refuse-a-save-that-changes-no-row` |
| RI-15 | Plan review before merging GH-40 (L1, L3, L4): a tombstone refusal gets its own SQLSTATE and code; outcome reading moves into the ORM-neutral core; the research reads outcomes by key. | `keep-a-deleted-aggregate-as-a-tombstone`, `define-an-orm-neutral-persistence-port-and-a-second-orm-adapter`, `research-applying-a-changed-specification-without-redeployment` |
| RI-16 | Plan review before merging GH-42 (L3): the deadline and the unknown outcome move into the ORM-neutral core; the Hibernate criteria of both reviews were removed again, since Hibernate is test-only (maintainer, 2026-12-19). | `define-an-orm-neutral-persistence-port-and-a-second-orm-adapter` |

## Handed over to backlog issues

* Apache AGE replaced by graph queries in a read-only subset of openCypher, translated by each database plugin into its
  own SQL (maintainer, 2026-12-27, "confirm all"; ADR-57): `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`
  adds it and removes AGE in the same change, without a deprecation since no release has shipped, and moves the tests
  and the deployment to PostgreSQL 19, which stay on PostgreSQL 18 until then; the research of query languages defines
  the subset. `keep-the-graph-in-step-with-committed-aggregates` and its requirement are deleted, since the graph
  becomes a view of the tables.
* **The research's proposals (maintainer, 2026-12-27, "confirm all"):** ADR-42 changed to several read-only languages
  parsed into one `SemanticQuery`; B1, B4, B5 into `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`
  (B4 also into `release-a-database-plugin-from-a-repository-of-its-own`); B2 the new
  `answer-graph-queries-in-a-subset-of-sparql`; B3 into `declare-semantic-graph-queries-on-the-librarys-own-repositories`;
  B6 into `measure-graph-queries-against-the-quality-goals`.
* **Gap review of `follow-transitive-relationships-with-recursive-sql` (N1 to N6, maintainer, 2026-12-27, "confirm all"):**
  the reached set instead of a refusal of unbounded paths, checks without AGE, the length of a step and the limits
  moved there from `answer-graph-queries-in-a-subset-of-opencypher-with-the-sql-of-each-database`, symmetric
  relationships and tombstones, and its two scenarios to rewrite.
* **One kind of pipeline and retrieval on every database (maintainer, 2026-12-31, "confirm all"):** `@IngestionPipeline`
  becomes `@DataPipeline` (`declare-data-pipelines-with-annotations`, an ingestion pipeline is one with a loading step);
  new OS-2 issues `declare-a-retrieval-data-pipeline-with-annotations` (the four steps of a graph RAG data pipeline and
  answering from it) and `store-and-search-vectors-in-each-database-plugin` (vectors and their search generated by
  each plugin, one Spring AI `VectorStore`).
* **The move to PostgreSQL 19, reviewed before merging GH-107 (G1 to G4, maintainer, 2026-12-31):** 010.0.1.1 becomes
  `move-the-deployment-to-postgresql-19-with-a-short-measured-pause` (copy, never link; the 18 volume kept until the
  comparison passes); new OS-3 issue 014.3 `move-to-a-new-major-version-of-the-database-without-a-pause` after 014 and
  the gateway's replication to a subscriber; two notes for SQL Gateway Composer in `open_issues.md`.
* **Graph writes in the write log (OI-13 b), dropped (GH-107):** the library writes no graph statement since Apache AGE
  is removed (ADR-57); every write is an aggregate's SQL.
* **Writes in a subset of openCypher (maintainer, 2026-12-31):** new OS-3 issue 021.3
  `write-aggregates-in-a-subset-of-opencypher`, not urgent: write clauses parsed into commands on aggregates that the
  repository checks and runs, never into SQL directly (ADR-55).
* **Publish on request with a version tag (maintainer, 2026-12-27, from a handoff):** new issue 007.5
  `publish-the-client-modules-on-request-with-a-version-tag` after 010.0.1; the repository (Maven Central or GitHub
  Packages) is its open question; 019 builds on it.
* **Data through the gateway in every demo (maintainer, 2026-12-27):** a dated design note in each of the 29 demo
  issues: data created through the gateway with the library's annotations for writes and reads, native SQL only for
  analytical questions.
* **Review of the next issue before merging GH-105 ((maintainer, 2026-12-27, "confirm all")):** R1 the named graphs of 013.1 and 013.1.1 as layers
  of the relational tables, ADR-21 to be replaced; R2 to R7 in 010.0.1 (openCypher only shown, one node's attributes,
  literals bound, the same limits, PostgreSQL 19 proved first, the parser only in its language module).
* **Plan-wide review before merging GH-105 (maintainer, 2026-12-27, "confirm all"):** P1 "the same rows in SQL and in
  Cypher" in 15 issues becomes "the same rows asked as a semantic query and in each enabled query language", since an
  openCypher query is answered by the same SQL; P2 008.1 keeps the inverse names, symmetric relationships done by
  GH-105, the undirected pattern in 010.0.1.
* **Practices of the ontology libraries of chapter 9 (maintainer, 2026-12-27: "please adopt any useful patterns"):**
  the OWL API's profile checker enforces ADR-22, a read-back with Apache Jena, sorted N-Triples for the inferred
  model's golden file, and Jena's rule reasoner as the test oracle of the inferred model, all in
  `check-the-ontologys-quality-in-the-build` (005.3).
* **Chapter 9, implementation (maintainer, 2026-12-27):** the embedding notes deferred with chapters 1–15 become
  `write-the-graphs-facts-as-sentences-for-retrieval` (011.2.2.1, stand-alone), on Spring AI, with its demo Backstage
  Pass (011.2.2.2, after the Employment demo); the role filter joins with 016.4, the transaction-log position with
  013.1, and 023.1 builds on it. The gaps of the review, confirmed: G1 the embedding model recorded with its
  vectors (011.2.2.1), G2 document chunks linked to concepts and G3 identity resolution with a review (011.2.6.1), G4
  saved queries as a regression set and G5 forms from query parameters (010.2). Parameterized query templates are covered by `write-analytical-queries-in-semantic-sql` (named,
  bound parameters); landing zones are a deployment concern outside this library; libraries versus database
  clients: the product is a library by `constr~java-library-for-client-applications~1`.
* **GraphQL and language as design (maintainer, 2026-12-27):** `treat-language-as-a-design-constraint` (005.1.1) with
  its demo Polyglot Registry (005.1.1.1); `answer-graphql-queries-over-the-semantic-model` (010.3) with its demo
  Heirloom (010.3.1).
* **Plan-wide review after GH-103 (P1 to P6, maintainer, 2026-12-27, "confirm all"):** no later issue builds on Apache
  AGE: `declare-semantic-graph-queries-on-the-librarys-own-repositories` without a graph store;
  `tune-the-property-graph-on-postgresql` renamed `tune-the-recursive-sql-on-postgresql`; the closure table and the
  native graph database compared with the plugin's SQL; three research issues reworded; PLAN without the deleted
  graph projection.
* Categories of data transformations (maintainer, 2026-12-27, "confirm all", GC1 to GC6): kinds of derivation,
  unpivot, conformance to a scheme, orphans, and quality figures per run in `declare-data-pipelines-with-annotations`;
  a target shape in `validate-instance-data-with-shapes-from-the-ontology`; mentions, matching, and recognizers in
  `resolve-entities-from-their-mentions`; categories and orphans in StreamForge, a sampled dry run in MovieStreamForge.
* ETL and ELT for ingestion into a semantic knowledge graph (maintainer, 2026-12-27, "confirm all"): ELT first, with
  only lossless conversions at intake (ADR-56), declared with annotations (`declare-data-pipelines-with-annotations`),
  and used by `demonstrate-a-data-ingestion-pipeline-on-a-video-streaming-platform` and
  `demonstrate-the-ingestion-pipeline-on-dated-versions-of-a-full-movie-dataset`; patterns of ETL and ELT tools
  (write, audit, publish; checks with a severity and a threshold; source contracts; lineage per attribute; counts that
  add up; the high-water mark and backfill, the dry run, freshness per source) in those three issues.
* Data ingestion as a design activity (maintainer, 2026-12-24, "confirm all", S1 to S5, GC1 to GC3): the StreamForge
  demo of an ingestion pipeline (`demonstrate-a-data-ingestion-pipeline-on-a-video-streaming-platform`); a run's
  provenance with distinct times, its program's version, and no local path (`separate-schema-instances-and-provenance-into-named-graphs`);
  placeholders kept raw, never a default (`validate-instance-data-with-shapes-from-the-ontology`); a question of
  unrelated patterns refused (`query-the-semantic-graph-from-spring-data-repositories`).
* MovieStreamForge, the StreamForge pipeline on dated snapshots of a full public movie dataset (maintainer, 2026-12-24):
  `demonstrate-the-ingestion-pipeline-on-dated-versions-of-a-full-movie-dataset`; MQ2 (maintainer, 2026-12-24): a demo
  only, never in CI; MQ1 (maintainer, 2026-12-24): no archive, changed rows only into the event sourcing, and a first
  load that takes no days through one gateway instance; MQ3 and MQ4 (maintainer, 2026-12-24): public data of public persons, the source named nowhere; MQ5 and the first load
  (maintainer, 2026-12-24): a checkpoint of the first snapshot, changed rows only as events, provenance per run, the
  graph in bulk, at most twice the direct load, in chunks of 1 to 8 MB that resume and give way.
* Batch, scheduled, and streaming ingestion workflows in the StreamForge demo (maintainer, 2026-12-24):
  `demonstrate-a-data-ingestion-pipeline-on-a-video-streaming-platform`, steps 10 to 12.
* The medallion architecture discarded (maintainer, 2026-12-25): Bronze, Silver, and Gold layers are out of the
  product's scope, which is the correct representation of lower-level transactions without moving business logic into
  the database; the medallion demos, the Silver layer and its six jobs, and their annotations are removed from the
  backlog, and the sections the earlier reviews added to the movie and data mesh demos are removed with them.
* Issue 020 waits for the first green installation run, with a rendering check of the host's values (maintainer,
  2026-12-24, N1 to N4): `provision-a-workspace-for-every-registered-account`.
* Pre-merge check of PR #100 (maintainer, 2026-12-27): `create-the-property-graph-through-the-gateway` keeps only the
  readiness check for a database without AGE; OI-2 settled by ADR-18 (each database projects its graph); graph queries
  through `sgc-jdbc` wait for the gateway as a note. From the gateway's handoff of its PR #116: groups resume after a
  rebuild of the database from the log (014.2); a write refused with `E-SGC-122` after its grants is retried once
  (016.4); approved commands keep their keys beyond the gateway's window (023.2).
* Several instances of a client sharing an event-handler group (maintainer, 2026-12-27):
  `handle-the-change-events-of-every-table-of-a-replicable-schema` gains a fencing number on each claim, an outbox for
  effects outside the database, and a fixed number of segments per group.
* Roles and permissions declared in annotations, checked by the library before the database's grants (maintainer,
  2026-12-25): `declare-roles-and-permissions-of-aggregates-in-annotations` (016.4); `let-a-language-model-propose-a-command-the-library-checks-and-runs` and
  ADR-55 check them first.
* Review of an article on governed enterprise agents (maintainer, 2026-12-25): knowing, deciding, and acting kept apart
  (ADR-55, README.md and AGENTS.md); a language model's proposed command checked and run by the library
  (`let-a-language-model-propose-a-command-the-library-checks-and-runs`, 023.2); every fact of an answer labelled
  stored, derived, or proposed (`answer-with-graph-facts-and-their-provenance`); an owner for every ontology module
  (`publish-one-ontology-module-per-bounded-context`). Already covered: several ontology modules (005.2 to 005.2.2),
  versioned and checked ontologies (005.2, 005.3), a model that cannot fall behind the code. Not adopted: a separate
  policy engine.
* Pre-merge check of PR #98 (maintainer, 2026-12-25): `run-the-driving-example-on-the-databases-own-driver` names
  its five gateway-only cases, reuses the setup of GH-95, and runs in `daily-ci.yml`; `release-a-database-plugin-from-a-repository-of-its-own`
  raises `SqlDatabase.SPI_VERSION` on a breaking change; the umbrella lists 011.1.2.1.
* The example on the database's own driver split (maintainer, 2026-12-25, G4):
  `run-the-driving-example-on-the-databases-own-driver` (011.1.2.1), without the contract kit, in the daily build.
* Consumers read the event tables (maintainer, 2026-12-25, P1 (b)): `run-several-applications-of-one-account-together-in-a-business-process` stays in OS-2 with
  `demonstrate-the-workspace-studio-with-a-repository-per-account` and `demonstrate-the-planning-patterns`; its consumers
  read the event tables by position, and `handle-the-change-events-of-every-table-of-a-replicable-schema` writes its change events into generated change tables.
* Pre-merge review of PR #96 (maintainer, 2026-12-25): ADR-16, the README, and AGENTS.md name the second connection
  (C1, C2); `find-and-choose-the-sql-generation-of-the-database-as-a-plugin` chooses the plugin by a build parameter
  and at run time, refuses a run-time database other than the build's, takes its SPI version from a compiled constant,
  leaves row counts to the connection, and runs the direct connection in the daily build (G1 to G5); the graph
  projector reads the change events of `handle-the-change-events-of-every-table-of-a-replicable-schema` (P2).
* Event handlers on change events of every table (maintainer, 2026-12-25): `handle-the-change-events-of-every-table-of-a-replicable-schema` (014.2, OS-3), the gateway's
  log translated into one stream of change events per table and delivered to `@EventHandler` methods once per handler,
  ADR-54 proposed; the gateway's answers (a handoff): no client reader of the log yet, entries keep their statements
  with parameters, the processed mark deduplicates, the library owns the consumer groups; the reader is a note for the
  gateway.
* Database plugins split (maintainer, 2026-12-25, A1 to A5): `load-the-sql-generation-of-each-database-as-a-plugin`
  into the direct connection (011.1.1), finding and choosing the plugin (011.1.2), and a plugin of its own repository
  (011.1.3, OS-4, after the publication); the migrations come from the `migration` goal; the Hibernate adapter is not
  in the list; the gateway is told from the database by a probe. From a handoff (HB1, HB2): the movie demo stages
  outside the log, and a business process follows `retried_as` of a retried dead letter.
* One quoting function for every name in generated SQL (maintainer, 2026-12-24, H1; gap review Q1 to Q5):
  `quote-every-name-the-library-writes-into-its-sql`, ADR-52: configured role names stay plain lowercase, the apply
  login is checked, values are bound, the workspaces module uses PostgreSQL's dialect, and a source check.
* Gap review of `keep-the-studio-and-every-workspace-to-their-allowed-traffic` (maintainer, 2026-12-24, T1 to T6).
* Gap review of `refuse-other-accounts-at-a-workspaces-address` (maintainer, 2026-12-24, "confirm all", R1 to R6):
  a login per workspace address with a host-only cookie, no credential reaching the application, 401 without a
  browser, most scenarios without pods, a pinned echo stand-in, and the cookie prefix only with HTTPS.
* Subgraphs as design boundaries (maintainer, 2026-12-24): named graphs by concern and by ownership, each fact in one
  subgraph, and ownership subgraphs placed on the gateway's shards
  (`research-subgraphs-as-design-boundaries-of-the-semantic-graph`); then (same day) each fact naming its subgraph,
  subgraphs declared and never created by a first write, moves between stages as changes of the aggregates, and a
  subgraph as the encapsulation boundary for access, validation, and monitoring.
* Gap review of `narrow-the-studios-rights-on-secrets` (maintainer, 2026-12-24, "confirm all", N1 to N4): an
  admission policy on the workspace label instead of a RoleBinding per workspace; delete-or-gone and create-or-kept;
  the upgrade from the chart of GH-83.
* Gap review of GH-83 (maintainer, 2026-12-24, "confirm all", G0 to G10): the umbrella
  `register-an-account-and-keep-its-workspace-to-it` closed with its three slices; the installation split into
  `install-the-workspace-studio-with-its-helm-chart`, `refuse-other-accounts-at-a-workspaces-address`, and
  `keep-the-studio-and-every-workspace-to-their-allowed-traffic`; pod scenarios in the daily CI, and locally where the
  user's cgroups are delegated.
* Ideas from a handoff of the gateway reviewed (maintainer, 2026-12-24, "confirm all"): the packaging workaround of
  GF-4 removed with the gateway's next release (`drop-the-gateway-packaging-workaround-with-the-next-gateway-release`);
  replica lag read from the gateway's gauge, and read-only roles on replicas
  (`demonstrate-a-semantic-data-mesh-of-the-reusable-ontology-modules`).
* Ideas on upper models reviewed (maintainer, 2026-12-23, "confirm all", U1 to U6): a lean upper module of metadata and
  common concepts, without a philosophical upper model (ADR-51, `share-a-lean-upper-module-across-the-ontology-modules`);
  one label and a definition by genus and difference per item (`check-the-ontologys-quality-in-the-build`, the Gene
  Course and Biology demos); reused relations and kinds of parthood, and partial imports
  (`compose-ontology-modules-that-reuse-each-others-concepts`); a plain scope, version IRIs, and terms that never change
  their meaning (`publish-one-ontology-module-per-bounded-context`); a Chemistry demo after the Biology demo
  (`demonstrate-a-chemistry-ontology-of-the-molecules-of-life`).
* Ideas on the limits of ontologies reviewed (maintainer, 2026-12-23, "confirm all"): lasting concepts and roles, and
  one term with several meanings linked by SKOS mappings (`compose-ontology-modules-that-reuse-each-others-concepts`);
  definitions, scope notes, and change notes (`describe-concepts-with-synonyms-in-several-languages`); competency
  questions decide the granularity, and no policy published as a cardinality restriction
  (`check-the-ontologys-quality-in-the-build`, ADR-50); policy shapes with their owners, and facts stated, unknown, or
  contradicting a rule (`validate-instance-data-with-shapes-from-the-ontology`, the Gene Course and Biology demos); a
  module's scope and assumptions in its header (`publish-one-ontology-module-per-bounded-context`); the reusable
  modules as data products of a semantic data mesh (`demonstrate-a-semantic-data-mesh-of-the-reusable-ontology-modules`).

* Ideas on ontology practice reviewed (maintainer, 2026-12-22, "confirm all"): ordered enumerations
  (`compare-the-values-of-an-ordered-enumeration`); relations between periods (`relate-two-periods-in-time`); one
  rule over a relationship with its own facts, exhaustive tests of derived relationships, and comparing times by value
  (`derive-relationships-by-rules`); hidden labels, language tags, labels from names (`describe-concepts-with-synonyms-in-several-languages`);
  official namespaces and an offline catalog (`publish-one-ontology-module-per-bounded-context`, `check-the-ontologys-quality-in-the-build`);
  an example for every leaf concept and relationship (`check-the-ontologys-quality-in-the-build`); each pair once under a broader relationship
  (`follow-inverse-and-symmetric-relationships-in-queries`); a complete schema graph and instance IRIs from identities
  (`separate-schema-instances-and-provenance-into-named-graphs`); a similarity threshold and one embedded note per subject
  (`ask-the-semantic-graph-in-natural-language`, `answer-with-graph-facts-and-their-provenance`); a canonical unit per dimension
  (`measure-quantities-in-units`).

Handed over by the maintainer on 2026-12-16; each is settled by its issue.

| Open issue | Question | Backlog issue |
|---|---|---|
| OI-2 | Are AGE's `cypher()` writes replicable through the gateway's transaction log, or does each database project its own graph? | `create-the-property-graph-through-the-gateway` |
| OI-4 | Which example of the book drives the product? | `specify-the-driving-example-from-the-book` |
| OI-5 | Where does a governance policy run: in the gateway or in the library? | `attach-governance-policies-to-concepts-and-attributes` |
| OI-6 | Does the gateway apply buffered asynchronous writes and a migration's DDL in log order? (no pause, no drain: decided) | `switch-a-client-application-to-a-new-model-version-through-the-gateway` |
| OI-7 | Does the gateway reach S3 and Vault with the host's instance role? | `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` |
| OI-10 | Can the gateway register a schema configuration and a login at run time? | `provision-a-workspace-for-every-registered-account` |
| OI-13 | Graph statements through the gateway as SQL's: (a) graph queries through `sgc-jdbc`, whose string parameters the gateway binds as `character varying`; (b) graph writes in the write log (`E-SGC-93`). Both wait for the reference project (notes in `open_issues.md`); its two contract tests open the contract kit of `test-the-library-at-every-level-against-the-gateway` (maintainer, 2026-12-16). | (a) `create-the-property-graph-through-the-gateway`, (b) `keep-the-graph-in-step-with-committed-aggregates` |
| RM-1 | Schema rules that cannot all hold are named when the model is read (review of a schema-driven extraction project, maintainer, 2026-12-18) | `follow-inverse-and-symmetric-relationships-in-queries`, `validate-instance-data-with-shapes-from-the-ontology` |
| RM-2 | A relationship followed from the wrong end is refused, not answered empty (same review) | `ask-the-semantic-graph-in-natural-language` |
| RM-3 | Every value a cited sentence states equals its fact's value (same review) | `answer-with-graph-facts-and-their-provenance` |
| RM-4 | Every rule a target store cannot enforce is listed, never lost silently (same review) | `run-the-property-graph-on-a-native-graph-database` |
| RM-5 | A starting semantic model from an existing database schema (same review) | `derive-the-semantic-model-from-an-existing-database-schema` |
| RM-6 | The specification as data: schema modes, held changes, lineage, who decided, idempotent activations, loss reports, typed data migration (same review) | `research-applying-a-changed-specification-without-redeployment` |
| CA-1 | An agent session restricted to review only, narrowed but never widened (review of a hosted data platform's coding agent, maintainer, 2026-12-22) | `deliver-a-workspace-request-with-an-ai-agent` |
| CA-2 | Unattended agent runs: the member's rights at run time, tools allowed beforehand, exact targets, a closing status line, a run by hand first (same review) | `deliver-a-workspace-request-with-an-ai-agent` |
| CA-3 | Each question and agent turn as a trace in the deployment's own database (same review) | `ask-the-semantic-graph-in-natural-language`, `deliver-a-workspace-request-with-an-ai-agent` |
| CA-4 | Cost limits per member and workspace, a warning, then a refusal (same review) | `deliver-a-workspace-request-with-an-ai-agent` |
| CA-5 | Shared skills: versions, a scan, servers confirmed at install, certified versions (same review) | `share-skills-between-workspaces` |
| CA-6 | The evaluation set of questions runs headless in the scoped check (same review) | `ask-the-semantic-graph-in-natural-language` |
| WS-1 | A run belongs to its business date; identity from the date and the row's key, a corrected file replaces that day's facts (review of a workflow scheduler's practices, maintainer, 2026-12-22) | `demonstrate-trusted-intake-of-a-daily-file` |
| WS-2 | Catch-up of missed days, oldest first, and a backfill of a past range with the same result (same review) | `demonstrate-trusted-intake-of-a-daily-file` |
| WS-3 | A run checks its own counts (same review) | `demonstrate-trusted-intake-of-a-daily-file` |
| WS-4 | A missing file is reported at its deadline (same review) | `demonstrate-trusted-intake-of-a-daily-file` |
| WS-5 | Each error tells the caller whether to retry, find again, fix the input, or stop (same review) | `tell-a-caller-whether-to-retry-find-again-or-stop` |
| WS-6 | A run's provenance as an OpenLineage run event (same review) | `demonstrate-trusted-intake-of-a-daily-file` |

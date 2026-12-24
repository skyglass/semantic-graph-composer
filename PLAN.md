# Plan

## Milestones

Renamed on 2026-12-16 (maintainer): SG-1 became OS-1 (the first MVP) and OS-2, SG-2 became OS-3, SG-3 OS-4, and SG-4 OS-5.

* **OS-1, the first MVP: a Spring Boot application's aggregates on PostgreSQL through the gateway.** The application
  annotates its aggregates; the library compiles the semantic model and generates the schema, the writes, the
  queries, and the Flyway migrations with its own PostgreSQL module (no ORM); the application's Spring Boot Flyway
  applies them through the gateway; writes go through the gateway synchronously or asynchronously with idempotency
  keys; a new model version rolls out without a pause. **The OS-1 demo** is the reference project's demo with a
  client application generated from the acceptance criteria of its own backlog
  (`demonstrate-a-client-application-generated-from-its-backlog`). Issues: done GH-1, GH-3, GH-5, GH-7, GH-9, GH-11, GH-13, GH-15, GH-17, GH-19, GH-23, GH-25, GH-30, GH-32, GH-34, GH-36, GH-38, GH-40, GH-42, GH-44, GH-46, GH-48, GH-52;
  `write-aggregates-asynchronously-with-idempotency-keys`,
  `switch-a-client-application-to-a-new-model-version-through-the-gateway`, `answer-a-conflicting-asynchronous-save`,
  `record-the-domain-events-of-every-aggregate`, `demonstrate-a-client-application-generated-from-its-backlog`,
  `print-the-banks-money-flow-reports-in-the-demo`. Measured by: the driving example runs
  its acceptance scenarios against a real gateway in CI, and an upgrade with a migration under write load loses no
  write.
* **OS-2, the workspace studio as a service, the graph, and other databases.** **The OS-2 demo** is a
  software-as-a-service application: every account connects a GitHub repository with its specification, which is
  mapped to the account's own deployment space at its own address, and every verified push is generated, migrated,
  and redeployed (`demonstrate-the-workspace-studio-with-a-repository-per-account`, `demonstrate-relationship-based-access-on-a-collaboration-platform`, with the workspace, repository,
  build, and redeploy issues 020 to 020.3); an account may connect several repositories, each deployed on its own
  with its own UI, working together in one business process
  (`run-several-applications-of-one-account-together-in-a-business-process`). **Demo 2, People Ontology**, comes first:
  a client application of people, families, employers, and places whose ontology classifies, follows relationships
  both ways and at any depth, derives relationships by rules, and keeps facts on a relationship
  (`demonstrate-the-semantic-graph-on-a-people-ontology`), then **demo 2.2, Employment**, one oversized story split into
  four small ones and delivered as four releases of one model (`demonstrate-the-employment-domain-delivered-story-by-story`),
  then **demo 2.3, Gene Course**, a browser learning course on real genes and the Gene Ontology, on standard
  vocabularies (`demonstrate-a-learning-course-on-genes-with-the-gene-ontology`), then **demo 2.4, Biology
  Ontology**, the tree of life explained by the genes each group gained, composed of the People and Gene Course
  ontologies (`demonstrate-a-biology-ontology-composed-of-the-people-and-gene-ontologies`), then **demo 2.7, StreamForge**,
  a data ingestion pipeline of a made-up video streaming platform: raw rows kept, provenance of every run, shapes from
  the ontology (`demonstrate-a-data-ingestion-pipeline-on-a-video-streaming-platform`; it needs no replicas and comes
  before demo 2.5), then **demo 2.7.1, StreamForge Medallion**, the same platform's dirty exports of three source
  systems through Bronze, Silver, and Gold layers, the six jobs of Silver shown one by one
  (`demonstrate-bronze-silver-and-gold-layers-on-the-streamforge-pipeline`; its parallel run through several gateway
  instances is demo 2.7.2 in OS-3, `demonstrate-parallel-bronze-ingestion-through-several-gateway-instances`), then
  **demo 2.8, MovieStreamForge**, the same pipeline on dated snapshots of a full public
  movie dataset, each run merging the latest version with the previous ones
  (`demonstrate-the-ingestion-pipeline-on-dated-versions-of-a-full-movie-dataset`), then **demo 2.5, Data
  Mesh**, the reusable ontology modules as data products behind gateway services of their own, read from replicas
  (`demonstrate-a-semantic-data-mesh-of-the-reusable-ontology-modules`, when the gateway has replicas),
  then **demo 2.6, Chemistry Ontology**, the molecules of the course's genes and their products, composed with the
  Gene Course and Biology ontologies on a lean upper module (`demonstrate-a-chemistry-ontology-of-the-molecules-of-life`,
  `share-a-lean-upper-module-across-the-ontology-modules`; it needs no replicas and can come before demo 2.5),
  then **demo 3, Data Catalog**, the data products of a
  company and who depends on whom (`demonstrate-a-data-catalog-of-who-depends-on-whom`), then **demo 4, Fact Tracing**, facts
  split into chains of statements and traced to their original facts in a tamper-evident ledger
  (`demonstrate-fact-tracing-with-a-tamper-evident-ledger`; the full product: `build-the-fact-tracing-product-on-the-semantic-graph`). **Demo 8, Need to Know**, follows: a
  collaboration platform where every person sees only the data their relationships allow
  (`demonstrate-relationship-based-access-on-a-collaboration-platform`). Also: the specification traced
  to the code, the property graph kept in step, Spring Data repositories, the deployment pipeline, and SQL generation
  loaded as a plugin for each database (`load-the-sql-generation-of-each-database-as-a-plugin`), so that Exasol
  or any other database gets a plugin of its own.
  **The business model pattern gallery** (ADR-45) starts here and grows through OS-4: each pattern demo is placed in
  the earliest milestone whose features it needs, smallest first, with the reusable annotations it needs (ADR-46) just
  before it, and walks the pipeline from its scenarios to the rollout of a new model version (maintainer, 2026-12-20).
  Issues: done GH-55, GH-57, GH-59, GH-61, GH-63, GH-65, GH-67, GH-69, GH-71, GH-73, GH-75, GH-77, GH-79, GH-81, GH-83, GH-85, GH-87, GH-89, GH-91.
* **OS-3, every fact is kept and replayable.** Domain events recorded with every change (in OS-1 already, as the source of truth; their event tables partitioned by recording time), personal data forgotten by crypto-shredding, the analytical PostgreSQL
  database replicated from the gateway's transaction log, event-sourcing checkpoints, replay, and as-of queries; a
  Silver layer of the global apply, whose six jobs (deduplication, conformance, type casting, change history, key
  mapping, reference joins) are triggers and functions of the schema with defaults and custom SQL
  (`transform-replicated-writes-into-a-silver-layer-when-the-global-apply-applies-them`).
* **OS-4, the ontology reasons, evolves, and travels.** Shapes that validate instance data, a second ORM, publication of the library, and process triggers with connector plugins (`declare-process-triggers-and-connector-plugins`).
* **OS-5, the specification studio and its agent.** The workspace studio of OS-2 grows a viewer and editor of the
  canonical specification (processes read-only, ADR-34) with a live preview of a local folder
  (`preview-a-local-specification-folder-live-in-the-studio`), the history of every process run
  (`show-every-process-run-from-the-transaction-log`), and an AI agent that turns requests into pull requests
  ([blueprint](doc/design/saas_blueprint.md)).

The book the maintainer sends chapter by chapter refines these milestones and the backlog
([reference material](doc/reference-material/README.md)).

## How the work is driven

Every issue makes one slice of the driving example work (its `## Demo Slice` section), the way Rewind Bank drives
the reference project. The driving examples (maintainer, 2026-12-16), numbered: **demo 1, Money Trail**, the OS-1 demo, a small bank whose
client is generated from its backlog ("follow the money, ask the graph, rewind the past"), **demo 2, People Ontology**,
OS-2, people, their families, employers, and places ("who is related to whom, and why"), **demo 2.2, Employment**,
OS-2, employments, their periods, job titles, and pay, delivered story by story ("who worked where, as what, since when,
and who may see the pay?"), **demo 2.3, Gene Course**, OS-2, a learning course on real genes, their Gene Ontology terms,
and their annotations ("what does this gene do, where in the cell, and what must I learn first?"), **demo 2.4, Biology Ontology**, OS-2, the tree of
life composed with the People and Gene Course ontologies ("which genes did each group gain, and what do they let it
do?"), **demo 2.7, StreamForge**, OS-2, an ingestion pipeline of trending videos ("where did this fact come from, and
what did the raw data say?"), **demo 2.7.1, StreamForge Medallion**, OS-2, Bronze, Silver, and Gold layers over
dirty data of three sources ("the pipeline passed every check, so why is the number wrong?"), **demo 2.8, MovieStreamForge**, OS-2, dated snapshots of a full public movie dataset merged
run by run ("what changed since the last version, and where did it come from?"), **demo 2.5, Data Mesh**, OS-2, the reusable ontology modules as data products ("whose data is this, and
who may build on it?"), **demo 2.6, Chemistry Ontology**, OS-2, the molecules of life composed with the Gene Course
and Biology ontologies ("what are a gene and its protein made of?"), **demo 3, Data Catalog**, OS-2, data
products, their bounded contexts, contracts, and versions ("who depends on whom"), **demo 4, Fact Tracing**, OS-2, facts
split into chains of statements with categories and weights, traced to their original facts, sealed in a tamper-evident
ledger, and weighed by independent audits ("where does this fact come from, and how much does it weigh?"; maintainer,
2026-12-18, which moved the later demos up by one), **demo 5, Semantic Graph Cache**, OS-5, a UI tool with the
opened project's folder tree and a text box whose text the AI agent turns into backlog changes, scenarios, model, code,
and migrations, applied live to the deployed process without redeploying it, reusing a cache of earlier requests'
results so a known request costs no tokens ("type what you want, and watch it run";
`demonstrate-the-semantic-graph-cache-from-a-request-to-a-running-process`; maintainer, 2026-12-18, which moved the
later demos up by one again), **demo 6, Trusted Intake**, OS-4, a
daily file ingested with its provenance and its shapes ("where did this fact come from, and may we trust it?"),
**demo 7, Ask Why**, the OS-2 demo, the workspace studio with two applications of one account and a context graph that explains their decisions,
and **demo 8, Need to Know**, also OS-2, a collaboration platform whose role-based access is a path in the graph
("permissions are paths in the graph").

## The pipeline first (maintainer, 2026-12-16)

OS-1 and OS-2 deliver the product's pipeline before the graph: the product described as backlog issues with acceptance
criteria and scenarios; the semantic model generated from them; the next Flyway migration generated from the change of
the model; the client switched to any new version through the gateway without a pause, the client's own Spring Boot Flyway
applying the generated scripts at startup, safe because a version removes only deprecated elements the deployed client
no longer uses (the build fails otherwise); and every write sent through SQL Gateway Composer,
asynchronously and idempotently, so it scales. The property graph and the semantic issues of the book follow.

## Delivery sequence

**Next issues:** OS-1: none left; OS-2: `provision-a-workspace-for-every-registered-account`, `connect-a-github-repository-to-a-workspace`, `build-and-verify-every-pushed-version`, `research-applying-a-changed-specification-without-redeployment`, `migrate-and-redeploy-every-verified-version`, `run-several-applications-of-one-account-together-in-a-business-process`, `trace-every-concept-from-specification-to-code`, `load-the-sql-generation-of-each-database-as-a-plugin`, `create-the-property-graph-through-the-gateway`, `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`, `declare-semantic-graph-queries-on-the-librarys-own-repositories`, `show-the-semantic-knowledge-graph-of-a-project-folder-live`, `keep-the-graph-in-step-with-committed-aggregates`, `describe-concepts-with-synonyms-in-several-languages`, `check-the-ontologys-quality-in-the-build`, `publish-one-ontology-module-per-bounded-context`, `compose-ontology-modules-that-reuse-each-others-concepts`, `follow-inverse-and-symmetric-relationships-in-queries`, `translate-relationships-that-carry-their-own-facts`, `derive-relationships-by-rules`, `tag-aggregates-with-governed-concepts`, `follow-transitive-relationships-with-recursive-sql`, `write-analytical-queries-in-semantic-sql`, `demonstrate-the-semantic-graph-on-a-people-ontology`, `demonstrate-the-employment-domain-delivered-story-by-story`, `demonstrate-a-learning-course-on-genes-with-the-gene-ontology`, `demonstrate-a-biology-ontology-composed-of-the-people-and-gene-ontologies`, `demonstrate-a-semantic-data-mesh-of-the-reusable-ontology-modules`, `demonstrate-the-data-life-cycle-from-a-request-to-enriched-data`, `demonstrate-fact-tracing-with-a-tamper-evident-ledger`, `demonstrate-a-data-catalog-of-who-depends-on-whom`, `build-the-business-model-pattern-gallery`, `research-the-supporting-patterns-in-the-library`, `keep-the-period-an-aggregate-or-relationship-is-valid`, `constrain-the-shape-of-a-relationship`, `demonstrate-the-association-patterns`, `merge-two-identities-of-one-object`, `demonstrate-the-patterns-for-referring-to-objects`, `move-an-aggregate-through-its-states`, `demonstrate-the-planning-patterns`, `keep-types-and-rules-as-data-at-a-knowledge-level`, `demonstrate-the-accountability-patterns`, `demonstrate-the-workspace-studio-with-a-repository-per-account`, `demonstrate-relationship-based-access-on-a-collaboration-platform`, `log-the-client-in-to-the-gateway-with-its-users-tokens`, `deploy-the-demo-to-aws`; OS-3: `measure-graph-queries-against-the-quality-goals`, `research-subgraphs-as-design-boundaries-of-the-semantic-graph`, `tune-the-property-graph-on-postgresql`, `measure-a-closure-table-of-transitive-relationships`, `define-members-by-a-query`, `compare-the-values-of-an-ordered-enumeration`, `relate-two-periods-in-time`, `demonstrate-the-trading-patterns`, `demonstrate-the-trading-package-patterns`, `demonstrate-the-derivative-contract-patterns`, `measure-quantities-in-units`, `demonstrate-the-observation-and-measurement-patterns`, `demonstrate-the-corporate-finance-observations`; OS-4: `run-the-property-graph-on-a-native-graph-database`, `project-the-transaction-log-into-a-native-graph-database`, `demonstrate-trusted-intake-of-a-daily-file`, `keep-accounts-of-append-only-entries`, `demonstrate-the-inventory-and-accounting-patterns`, `demonstrate-the-accounting-models-on-a-phone-service`; OS-5: `demonstrate-the-semantic-graph-cache-from-a-request-to-a-running-process`, `ask-the-semantic-graph-in-natural-language`, `answer-with-graph-facts-and-their-provenance`, `research-a-linked-data-knowledge-graph-as-training-data-for-hosted-language-models`, `research-linking-imdb-movies-into-the-linked-data-knowledge-graph-by-their-keywords`, `research-reusing-standard-vocabularies-in-the-linked-data-knowledge-graph`, `research-semantic-architectures-on-the-semantic-graph-composer`, `research-semantic-data-fabric-on-the-semantic-graph-composer`, `research-a-semantic-data-mesh-on-the-semantic-graph-composer`, `research-a-data-centric-architecture-on-the-semantic-graph-composer`, `research-semantic-recommendations-on-the-semantic-graph-composer`, `research-a-semantic-lakehouse-on-the-semantic-graph-composer`, `research-semantic-data-virtualization-on-the-semantic-graph-composer`, `research-semantic-data-catalogs-on-the-semantic-graph-composer`, `research-graph-retrieval-augmented-generation-on-the-semantic-graph-composer`; last, only when a customer asks for it (maintainer, 2026-12-20): `derive-the-semantic-model-from-an-existing-database-schema`

**Deferred:** `run-an-existing-jpa-application-through-the-gateway-unchanged`, then
`give-hibernate-writes-their-idempotency-keys` and `query-the-semantic-graph-from-spring-data-repositories` (Spring Data
JPA needs Hibernate): Hibernate is an experiment outside the product in this phase (maintainer, 2026-12-17).
`deploy-from-github-actions-without-stored-cloud-credentials`: no deployment to AWS from the CI pipeline is planned; the
daily CI build runs the local deployment's rollout test instead, and gitleaks in CI belongs to
`guard-the-repository-against-leaked-secrets` (maintainer, 2026-12-22).
`run-the-local-deployment-on-several-gateway-instances`: until SQL Gateway Composer supports several instances
(maintainer, 2026-12-22).

A decimal number (005.1) places an issue between two others without renumbering. The next issue is the first of "Next issues" still in [`doc/backlog/`](doc/backlog/), otherwise the lowest-numbered one.

Text descriptions generated from the semantic model for retrieval-augmented generation by a language model (book,
chapters 9 and 13, "embedding notes"), deferred until now, are part of `answer-with-graph-facts-and-their-provenance`
(maintainer, 2026-12-16).

Done: `GH-1 prove-the-generated-statements-through-a-real-gateway` (the generated statements, the graph, and Hibernate's asynchronous writes through a real gateway; [changeset](doc/changesets/0.1.0/0001-prove-the-generated-statements-through-a-real-gateway.md)); `001-bootstrap-the-semantic-graph-composer` (the spec-driven skeleton: six Maven modules, the annotations, the
semantic model processor with its JSON model and OWL ontology, the relational and graph translators, semantic queries
in SQL and openCypher, Hibernate's dialect and asynchronous writes for `sgc-jdbc`, Spring Boot auto-configuration, and
the Cucumber and OpenFastTrace evidence; [changeset](doc/changesets/0.1.0/001-bootstrap-the-semantic-graph-composer.md)).

Synchronized with the reference project on 2026-12-15 (`follow-the-reference-project`): `sgc-jdbc` 0.1.2,
`/* sgc: async */` markers, and the transaction log work of its phase 2.

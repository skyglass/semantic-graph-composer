# Plan

## Milestones

* **SG-1, the first concept reaches SQL and the graph through the gateway.** The annotations, the compiled semantic
  model and ontology, the relational schema and property graph, semantic queries in SQL and openCypher, Hibernate and
  Spring Boot on `sgc-jdbc` with asynchronous writes, the model generated from the specification, and the driving
  example of the book running against a real SQL Gateway Composer.
* **SG-2, every fact is kept and replayable.** Domain events recorded with every change, the analytical PostgreSQL
  database replicated from the gateway's transaction log, event-sourcing checkpoints, replay, and as-of queries.
* **SG-3, the ontology reasons, evolves, and travels.** Shapes that validate instance data, a second ORM, and publication of the library.
* **SG-4, the workspace studio.** A software-as-a-service tool deployed with SQL Gateway Composer: registration with
  Keycloak, a workspace per account (schema, namespace, address), a connected GitHub repository whose every verified
  push migrates and redeploys, the specification studio, and an AI agent that turns requests into pull requests
  ([blueprint](doc/design/saas_blueprint.md)).

The book the maintainer sends chapter by chapter refines these milestones and the backlog
([reference material](doc/reference-material/README.md)).

## How the work is driven

Every issue makes one slice of the driving example work (its `## Demo Slice` section), the way Rewind Bank drives
the reference project. The example is chosen in `specify-the-driving-example-from-the-book`; the book's candidates are
the People Ontology (chapters 1–7) and the StreamForge data catalog (chapters 8–13).

## The pipeline first (maintainer, 2026-12-16)

SG-1 delivers the product's pipeline before the graph: the product described as backlog issues with acceptance
criteria and scenarios; the semantic model generated from them; the next Flyway migration generated from the change of
the model; the client switched to any new version through the gateway without a pause, the client's own Spring Boot Flyway
applying the generated scripts at startup, safe because a version removes only deprecated elements the deployed client
no longer uses (the build fails otherwise); and every write sent through SQL Gateway Composer,
asynchronously and idempotently, so it scales. The property graph and the semantic issues of the book follow.

## Delivery sequence

**Next issues:** `test-the-library-at-every-level-against-the-gateway`, `specify-the-driving-example-from-the-book`, `derive-scenarios-from-backlog-acceptance-criteria`, `generate-the-semantic-model-from-the-specification`, `trace-every-concept-from-specification-to-code`, `apply-the-relational-schema-through-the-gateway`, `generate-the-migration-from-the-change-of-the-semantic-model`, `write-aggregates-asynchronously-with-idempotency-keys`, `switch-a-client-application-to-a-new-model-version-through-the-gateway`, `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`, `deploy-from-github-actions-without-stored-cloud-credentials`, `describe-concepts-with-synonyms-in-several-languages`, `publish-one-ontology-module-per-bounded-context`, `create-the-property-graph-through-the-gateway`, `follow-inverse-and-symmetric-relationships-in-queries`, `translate-relationships-that-carry-their-own-facts`, `tag-aggregates-with-governed-concepts`, `keep-the-graph-in-step-with-committed-aggregates`, `query-the-semantic-graph-from-spring-data-repositories`, `follow-transitive-relationships-with-recursive-sql`

A decimal number (005.1) places an issue between two others without renumbering. The next issue is the first of "Next issues" still in [`doc/backlog/`](doc/backlog/), otherwise the lowest-numbered one.

Deferred: text descriptions generated from the semantic model for retrieval-augmented generation by a language model
(book, chapters 9 and 13, "embedding notes"); an SG-3 idea, not yet an issue.

Done: `GH-1 prove-the-generated-statements-through-a-real-gateway` (the generated statements, the graph, and Hibernate's asynchronous writes through a real gateway; [changeset](doc/changesets/0.1.0/0001-prove-the-generated-statements-through-a-real-gateway.md)); `001-bootstrap-the-semantic-graph-composer` (the spec-driven skeleton: six Maven modules, the annotations, the
semantic model processor with its JSON model and OWL ontology, the relational and graph translators, semantic queries
in SQL and openCypher, Hibernate's dialect and asynchronous writes for `sgc-jdbc`, Spring Boot auto-configuration, and
the Cucumber and OpenFastTrace evidence; [changeset](doc/changesets/0.1.0/001-bootstrap-the-semantic-graph-composer.md)).

Synchronized with the reference project on 2026-12-15 (`follow-the-reference-project`): `sgc-jdbc` 0.1.2,
`/* sgc: async */` markers, and the transaction log work of its phase 2.

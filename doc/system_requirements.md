# System Requirements

## Introduction

Semantic Graph Composer is a Java library for client applications of
[SQL Gateway Composer](https://github.com/skyglass/sql-gateway-composer), its reference project. It merges two ideas:

* **Semantic knowledge graphs.** A semantic knowledge graph is a knowledge graph built on logical models known as
  ontologies: concepts, their relationships, and their rules, in terms that domain experts understand and that machines
  can reason over.
* **Domain-driven, spec-driven development.** The domain model is generated from the specification. Backlog
  acceptance criteria become Gherkin scenarios, Cucumber proves them, and OpenFastTrace traces every requirement,
  concept, and decision to the code and the tests.

The library is the client side of SQL Gateway Composer:

* Developers mark the domain-driven design classes of their application with the composer's annotations.
* The build compiles them into a semantic model and publishes it as an OWL ontology.
* The library translates the model and its queries into SQL and into graph statements and sends them through the
  gateway's JDBC driver, `sgc-jdbc`, and save and find the aggregates with the library's own repository, without an ORM.
* SQL Gateway Composer makes the database replicable and replayable. It buffers asynchronous transactions on scalable
  instances, orders them with Raft, and keeps them in S3-compatible storage. That transaction log feeds an analytical
  PostgreSQL database with event-sourcing checkpoints and current state.
* **Query standards that evolve with the field.** Semantic knowledge graphs (RDF, OWL, SPARQL) and property graphs
  (openCypher, ISO GQL) are converging: RDF-star and SPARQL-star bring facts on relationships to RDF, GQL standardises
  property-graph queries, and SQL/PGQ puts graph patterns into SQL. The library combines the best of both: one semantic
  model with the logical rigour of an ontology, answered with fast graph traversal and with inference, and queried in
  the standard a client application configures, or in a combination of them, each translated through the one semantic
  query. Every query standard is a pluggable part, added, upgraded, or retired as the standards change, without
  changing the model or the stored data (maintainer, 2026-12-20;
  `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`).

## Notation

This document defines the product feature with OpenFastTrace and is the index of every requirement. The requirements
are grouped by feature, and a feature is one bounded context of the [domain model](design/domain/README.md) (ADR-12):

```text
doc/system_requirements.md                         feat~semantic-graph-composer~1 and this index
doc/design/domain/<context>/feature.md             feat~<context>~1, covers the product feature
doc/design/domain/<context>/requirements/<requirement>/requirement.md
                                                   req~<requirement>~N, covers feat~<context>~1
doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature
                                                   scn~<context>.<use-case>-<behavior>~N
```

Gherkin scenarios are OpenFastTrace `scn` items (ADR-13). Items with `Status: proposed` are specified but not yet
implemented, and scenarios tagged `@pending` do not run yet; see
[Staging Proposed Trace Items](developer_guide.md#staging-proposed-trace-items).

## Features

### Semantic Graph Composer

`feat~semantic-graph-composer~1`

A semantic graph composer is a formal, logical blueprint of a subject area—defining concepts, relationships, and rules using high-level models that are easy for domain experts to understand and that can be used as the foundation for efficient, scalable data storage and computation, using behaviour- and domain-driven design tactical patterns, spec-driven development, Cucumber, OFT tracing, and semantic-graph-composer annotations that mark aggregate objects and the other annotated domain-driven design model classes, from which the corresponding SQL and graph query statements are generated and sent to sql-gateway-composer instances, which serve as a replicable, replayable database, with replication to any database and buffering of asynchronous transactions on scalable instances, with Raft and S3-compatible storage serving as the transaction log of an analytical database with event-sourcing checkpoints and current state.

Status: proposed

Needs: feat

## Requirements

| Feature | Requirement | Use cases |
|---------|-------------|-----------|
| [`feat~semantic-model~1`](design/domain/semantic-model/feature.md) | [`req~describe-the-domain-with-semantic-annotations~1`](design/domain/semantic-model/requirements/describe-the-domain-with-semantic-annotations/requirement.md) Describe the Domain with Semantic Annotations | `semantic-model-compiler` |
|  | [`req~publish-the-semantic-model-as-an-ontology~1`](design/domain/semantic-model/requirements/publish-the-semantic-model-as-an-ontology/requirement.md) Publish the Semantic Model as an Ontology | `ontology-exporter` |
|  | [`req~generate-the-semantic-model-from-the-specification~1`](design/domain/semantic-model/requirements/generate-the-semantic-model-from-the-specification/requirement.md) Generate the Semantic Model from the Specification | `semantic-model-generator` |
|  | [`req~describe-concepts-with-synonyms-in-several-languages~1`](design/domain/semantic-model/requirements/describe-concepts-with-synonyms-in-several-languages/requirement.md) Describe Concepts with Synonyms in Several Languages | `concept-describer` |
|  | [`req~publish-one-ontology-module-per-bounded-context~1`](design/domain/semantic-model/requirements/publish-one-ontology-module-per-bounded-context/requirement.md) Publish One Ontology Module per Bounded Context | `ontology-module-publisher` |
|  | [`req~tag-aggregates-with-governed-concepts~1`](design/domain/semantic-model/requirements/tag-aggregates-with-governed-concepts/requirement.md) Tag Aggregates with Governed Concepts | `concept-scheme-tagger` |
|  | [`req~validate-instance-data-with-shapes-from-the-ontology~1`](design/domain/semantic-model/requirements/validate-instance-data-with-shapes-from-the-ontology/requirement.md) Validate Instance Data with Shapes from the Ontology | `shape-validator` |
|  | [`req~attach-governance-policies-to-concepts-and-attributes~1`](design/domain/semantic-model/requirements/attach-governance-policies-to-concepts-and-attributes/requirement.md) Attach Governance Policies to Concepts and Attributes | `governance-policy-publisher` |
| [`feat~translation~1`](design/domain/translation/feature.md) | [`req~translate-the-semantic-model-into-relational-tables~1`](design/domain/translation/requirements/translate-the-semantic-model-into-relational-tables/requirement.md) Translate the Semantic Model into Relational Tables | `relational-schema-translator` |
|  | [`req~translate-the-semantic-model-into-a-property-graph~1`](design/domain/translation/requirements/translate-the-semantic-model-into-a-property-graph/requirement.md) Translate the Semantic Model into a Property Graph | `graph-schema-translator`, `graph-schema-creator` |
|  | [`req~translate-a-semantic-query-into-sql-and-cypher~1`](design/domain/translation/requirements/translate-a-semantic-query-into-sql-and-cypher/requirement.md) Translate a Semantic Query into SQL and Cypher | `semantic-query-translator` |
|  | [`req~follow-transitive-relationships-with-recursive-sql~1`](design/domain/translation/requirements/follow-transitive-relationships-with-recursive-sql/requirement.md) Follow Transitive Relationships with Recursive SQL | `transitive-query-translator` |
|  | [`req~answer-graph-queries-in-a-subset-of-opencypher~1`](design/domain/translation/requirements/answer-graph-queries-in-a-subset-of-opencypher/requirement.md) Answer Graph Queries in a Subset of openCypher | `opencypher-query-parser` |
|  | [`req~generate-the-migration-from-the-change-of-the-semantic-model~1`](design/domain/translation/requirements/generate-the-migration-from-the-change-of-the-semantic-model/requirement.md) Generate the Migration from the Change of the Semantic Model | `migration-generator` |
|  | [`req~follow-inverse-and-symmetric-relationships-in-queries~1`](design/domain/translation/requirements/follow-inverse-and-symmetric-relationships-in-queries/requirement.md) Follow Inverse and Symmetric Relationships in Queries | `relationship-direction-translator` |
|  | [`req~derive-relationships-by-rules~1`](design/domain/translation/requirements/derive-relationships-by-rules/requirement.md) Derive Relationships by Rules | `rule-relationship-translator` |
|  | [`req~translate-relationships-that-carry-their-own-facts~1`](design/domain/translation/requirements/translate-relationships-that-carry-their-own-facts/requirement.md) Translate Relationships That Carry Their Own Facts | `qualified-relationship-translator` |
|  | [`req~separate-schema-instances-and-provenance-into-named-graphs~1`](design/domain/translation/requirements/separate-schema-instances-and-provenance-into-named-graphs/requirement.md) Separate Schema, Instances, and Provenance into Named Graphs | `named-graph-translator` |
| [`feat~persistence~1`](design/domain/persistence/feature.md) | [`req~persist-aggregates-through-the-gateway-with-hibernate~1`](design/domain/persistence/requirements/persist-aggregates-through-the-gateway-with-hibernate/requirement.md) Persist Aggregates through the Gateway with Hibernate | `gateway-persistence-configurer` |
|  | [`req~persist-aggregates-through-the-gateway~1`](design/domain/persistence/requirements/persist-aggregates-through-the-gateway/requirement.md) Persist Aggregates through the Gateway | `aggregate-repository` |
|  | [`req~apply-the-relational-schema-through-the-gateway~1`](design/domain/persistence/requirements/apply-the-relational-schema-through-the-gateway/requirement.md) Apply the Relational Schema through the Gateway | `relational-schema-migrator` |
|  | [`req~configure-the-semantic-graph-in-a-spring-boot-application~1`](design/domain/persistence/requirements/configure-the-semantic-graph-in-a-spring-boot-application/requirement.md) Configure the Semantic Graph in a Spring Boot Application | `spring-boot-configurer` |
|  | [`req~query-the-semantic-graph-from-spring-data-repositories~1`](design/domain/persistence/requirements/query-the-semantic-graph-from-spring-data-repositories/requirement.md) Query the Semantic Graph from Spring Data Repositories | `semantic-repository-query-runner` |
|  | [`req~declare-semantic-graph-queries-on-repositories~1`](design/domain/persistence/requirements/declare-semantic-graph-queries-on-repositories/requirement.md) Declare Semantic Graph Queries on Repositories | `semantic-graph-query-runner` |
|  | [`req~write-aggregates-asynchronously-with-idempotency-keys~1`](design/domain/persistence/requirements/write-aggregates-asynchronously-with-idempotency-keys/requirement.md) Write Aggregates Asynchronously with Idempotency Keys | `idempotent-asynchronous-writer` |
|  | [`req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1`](design/domain/persistence/requirements/switch-a-client-application-to-a-new-model-version-through-the-gateway/requirement.md) Switch a Client Application to a New Model Version through the Gateway | `model-version-switcher` |
|  | [`req~choose-the-sql-generation-of-the-database~1`](design/domain/persistence/requirements/choose-the-sql-generation-of-the-database/requirement.md) Choose the SQL Generation of the Database | `database-plugin-chooser` |
|  | [`req~switch-between-the-gateway-and-the-databases-own-driver~1`](design/domain/persistence/requirements/switch-between-the-gateway-and-the-databases-own-driver/requirement.md) Switch between the Gateway and the Database's Own Driver | `connection-detector` |
|  | [`req~test-a-client-application-through-the-gateway~1`](design/domain/persistence/requirements/test-a-client-application-through-the-gateway/requirement.md) Test a Client Application through the Gateway | `test-gateway-provider` |
|  | [`req~tell-a-caller-what-to-do-after-an-error~1`](design/domain/persistence/requirements/tell-a-caller-what-to-do-after-an-error/requirement.md) Tell a Caller What to Do after an Error | `next-step-adviser` |
| [`feat~analytics~1`](design/domain/analytics/feature.md) | [`req~record-the-domain-events-of-every-aggregate~1`](design/domain/analytics/requirements/record-the-domain-events-of-every-aggregate/requirement.md) Record the Domain Events of Every Aggregate | `domain-event-recorder` |
|  | [`req~replay-from-event-sourcing-checkpoints~1`](design/domain/analytics/requirements/replay-from-event-sourcing-checkpoints/requirement.md) Replay from Event-Sourcing Checkpoints | `checkpoint-replayer` |
|  | [`req~query-current-state-and-history-in-the-analytical-database~1`](design/domain/analytics/requirements/query-current-state-and-history-in-the-analytical-database/requirement.md) Query Current State and History in the Analytical Database | `analytical-state-reader` |
| [`feat~specification~1`](design/domain/specification/feature.md) | [`req~derive-scenarios-from-backlog-acceptance-criteria~1`](design/domain/specification/requirements/derive-scenarios-from-backlog-acceptance-criteria/requirement.md) Derive Scenarios from Backlog Acceptance Criteria | `scenario-deriver` |
|  | [`req~trace-every-concept-from-specification-to-code~1`](design/domain/specification/requirements/trace-every-concept-from-specification-to-code/requirement.md) Trace Every Concept from Specification to Code | `semantic-trace-checker` |
| [`feat~workspaces~1`](design/domain/workspaces/feature.md) | [`req~provision-a-workspace-for-every-registered-account~1`](design/domain/workspaces/requirements/provision-a-workspace-for-every-registered-account/requirement.md) Provision a Workspace for Every Registered Account | `workspace-provisioner`, `account-registrar` |
|  | [`req~connect-a-github-repository-to-a-workspace~1`](design/domain/workspaces/requirements/connect-a-github-repository-to-a-workspace/requirement.md) Connect a GitHub Repository to a Workspace | `repository-connector` |
|  | [`req~build-and-verify-every-pushed-version~1`](design/domain/workspaces/requirements/build-and-verify-every-pushed-version/requirement.md) Build and Verify Every Pushed Version | `version-verifier` |
|  | [`req~migrate-and-redeploy-every-verified-version~1`](design/domain/workspaces/requirements/migrate-and-redeploy-every-verified-version/requirement.md) Migrate and Redeploy Every Verified Version | `workspace-deployer` |
|  | [`req~view-and-edit-the-canonical-specification~1`](design/domain/workspaces/requirements/view-and-edit-the-canonical-specification/requirement.md) View and Edit the Canonical Specification | `specification-studio` |
|  | [`req~deliver-a-workspace-request-with-an-ai-agent~1`](design/domain/workspaces/requirements/deliver-a-workspace-request-with-an-ai-agent/requirement.md) Deliver a Workspace Request with an AI Agent | `request-agent` |
|  | [`req~keep-every-workspace-to-its-own-account~1`](design/domain/workspaces/requirements/keep-every-workspace-to-its-own-account/requirement.md) Keep Every Workspace to Its Own Account | `workspace-isolator` |
|  | [`req~show-a-person-their-workspace~1`](design/domain/workspaces/requirements/show-a-person-their-workspace/requirement.md) Show a Person Their Workspace | `workspace-viewer` |
|  | [`req~keep-a-workspace-applications-connections-alive~1`](design/domain/workspaces/requirements/keep-a-workspace-applications-connections-alive/requirement.md) Keep a Workspace Application's Connections Alive | `workspace-application` |

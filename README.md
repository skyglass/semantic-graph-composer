# Semantic Graph Composer (`semantic-graph-composer`)

A Semantic Knowledge Graph (SKG) is a knowledge graph built on logical models known as ontologies.

## The main feature

> A semantic graph composer is a formal, logical blueprint of a subject area—defining concepts, relationships, and rules using high-level models that are easy for domain experts to understand and that can be used as the foundation for efficient, scalable data storage and computation, using behaviour- and domain-driven design tactical patterns, spec-driven development, Cucumber, OFT tracing, and semantic-graph-composer annotations that mark aggregate objects and the other annotated domain-driven design model classes, from which the corresponding SQL and graph query statements are generated and sent to sql-gateway-composer instances, which serve as a replicable, replayable database, with replication to any database and buffering of asynchronous transactions on scalable instances, with Raft and S3-compatible storage serving as the transaction log of an analytical database with event-sourcing checkpoints and current state.

In practice:

* **Describe the subject area once.** Mark the domain-driven design classes of your application with the composer's
  annotations: `@Aggregate`, `@DomainEntity`, `@ValueObject`, `@Concept` (label, definition, broader concepts),
  `@Identity`, `@Attribute`, `@Relation` (inverse, cardinality, transitive, symmetric), `@DomainEvent` (with its
  `@RecordedAt` time), `@Rule`, `@AsynchronousWrites`, `@AggregateVersion`, and `@RegisteredEvents`, the events an
  aggregate registers for its next save or delete, which records them in the same transaction.
* **Get a semantic model and an ontology from the build.** The annotation processor validates the model, fails the
  build with errors that say what to change, and puts the model (JSON) and its OWL ontology (Turtle) into your jar.
* **One question, asked as a graph.** The model becomes a relational schema on the database behind SQL Gateway
  Composer, and the graph is a view of its tables: a `SemanticQuery`, or the same question in a subset of openCypher,
  becomes the SQL of the database's plugin, with recursive SQL for paths of any length. No graph extension, no second
  copy of the data.
* **Query standards that evolve with the field.** Semantic knowledge graphs (RDF, OWL, SPARQL) and property graphs
  (openCypher, ISO GQL) are converging: RDF-star and SPARQL-star bring facts on relationships to RDF, GQL standardises
  property-graph queries, and SQL/PGQ puts graph patterns into SQL. The library combines the best of both: one semantic
  model with the logical rigour of an ontology, answered with fast graph traversal and with inference, and queried in
  the standard a client application configures, or in a combination of them, each translated through the one semantic
  query. Every query standard is a pluggable part, added, upgraded, or retired as the standards change, without
  changing the model or the stored data (maintainer, 2026-12-20;
  `research-sparql-and-cypher-as-query-languages-of-the-semantic-graph`).
* **No ORM needed.** The library's own repository saves and finds the annotated aggregates through the gateway.
  Aggregates marked `@AsynchronousWrites` are written with the gateway's `/* sgc: async */` marker and an idempotency
  key, buffered, and applied in batches.
* **Knowing, deciding, and acting kept apart.** A language model may interpret a request and propose a query or a
  command, but it never holds the authority to act: the ontology defines what things mean, the database behind the
  gateway holds the authoritative facts, the semantic model's rules, the permissions its annotations give the caller's roles, and
  then the caller's database rights decide whether a proposal may run, and the repositories run it through the gateway and report its outcome (ADR-55, maintainer,
  2026-12-25; `ask-the-semantic-graph-in-natural-language`,
  `let-a-language-model-propose-a-command-the-library-checks-and-runs`).
* **Spec-driven.** Backlog acceptance criteria become Gherkin scenarios, Cucumber proves them, and OpenFastTrace
  traces every requirement, decision, and scenario to the code.

```java
@Aggregate
@AsynchronousWrites
@Concept(definition = "A request of a customer to buy products")
public class Order {
    @Identity String orderId;
    @Attribute(required = true) BigDecimal total;
    @Relation List<Product> contains;
}

List<Map<String, Object>> titles = semanticGraph.query(
        SemanticQuery.from("Customer").where("fullName", "Ada").follow("placed").follow("contains").select("title"));
```

## Relation to SQL Gateway Composer

[SQL Gateway Composer](https://github.com/skyglass/sql-gateway-composer) is the official reference project of this
one. Semantic Graph Composer is its client-side library: every statement it generates goes through the gateway's
instances, which make the database replicable and replayable; the gateway is the recommended connection, and the
database's own driver is the second one, chosen by the JDBC URL alone (ADR-53). Its JDBC driver, `sgc-jdbc`, is not published yet;
build it from the reference project ([user guide](doc/user-guide/README.md#use-the-sgc-jdbc-driver)).

## Modules

| Module | What a client application uses it for |
|---|---|
| `semantic-graph-annotations` | the annotations of its domain model |
| `semantic-graph-processor` | the annotation processor of its build |
| `semantic-graph-model` | the semantic model, its validation, JSON, and OWL ontology |
| `semantic-graph-sql-spi` | what the library generates for a database, implemented once per database |
| `semantic-graph-sql-postgresql` | the SQL of PostgreSQL, generated without an ORM |
| `semantic-graph-opencypher` | graph questions in a read-only subset of openCypher, parsed into a semantic query |
| `semantic-graph-translator` | SQL and openCypher from the model and from semantic queries |
| `semantic-graph-maven-plugin` | the annotated model from `model.md`, the specification check, and the Flyway migration |
| `semantic-graph-hibernate` | an experiment, not part of the product in this phase: Hibernate through the gateway |
| `semantic-graph-spring` | Spring Boot auto-configuration and the `SemanticGraphTemplate` |

## Further Information

* [System requirements](doc/system_requirements.md) and [design](doc/design_index.md)
* [Plan](PLAN.md) and [backlog](doc/backlog/)
* [Developer guide](doc/developer_guide.md) and [user guide](doc/user-guide/README.md)
* [Reference material](doc/reference-material/README.md): the book the backlog is drawn from, chapter by chapter
* [Changelog](doc/changes/changelog.md)

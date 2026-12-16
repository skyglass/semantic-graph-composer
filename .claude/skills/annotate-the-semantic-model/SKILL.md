---
name: annotate-the-semantic-model
description: Turn a context model into annotated Java classes with the semantic graph composer annotations (@Ontology, @Aggregate, @DomainEntity, @ValueObject, @Concept, @Identity, @Attribute, @Relation, @DomainEvent, @Rule, @AsynchronousWrites). Use when a client application or the demo writes or changes its domain model.
---

# Annotate the Semantic Model

| Model element | Java |
|---|---|
| Ontology | `@Ontology(namespace = "...", prefix = "...")` on the package |
| Aggregate | a class `@Aggregate`; `@AsynchronousWrites` when the gateway may buffer its writes |
| Entity | a class `@DomainEntity` |
| Value object | a record or class `@ValueObject` |
| Label, definition, broader concepts | `@Concept(label = ..., definition = ..., broader = X.class)` |
| Identity | one field `@Identity` |
| Attribute | a field `@Attribute`; `type = Datatype.X` only when the Java type does not name it |
| Relationship | a field `@Relation(inverse = ..., transitive = ..., symmetric = ...)` of the target type, or a collection of it for MANY |
| Rule | `@Rule(id = "dom~...~1", statement = "...")` on the class |
| Domain event | a record `@DomainEvent(aggregate = X.class, version = n)` |

Rules:

* Declare a relationship on one side only and name the other direction as its inverse.
* With Hibernate, the same class is the JPA entity: the table and column names follow ADR-5 (snake case).
* When the model is generated from the specification, never edit the generated `<Concept>Base` (ADR-20).
* Build: every `E-SGR-*` error is fixed in the model, never by weakening an annotation. Then read
  `target/classes/META-INF/semantic-graph/semantic-model.ttl` with the domain expert.

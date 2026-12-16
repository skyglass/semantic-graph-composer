# Semantic Model Model

The semantic model is the formal, logical blueprint of a subject area. Developers mark the domain-driven design classes of their application with the composer's annotations (aggregates, entities, value objects, concepts of the taxonomy, identities, attributes, relationships, domain events, and rules), and the build compiles them into the semantic model and publishes it as an OWL ontology that domain experts and ontology tools read. Later, the model's shape is generated from the specification itself.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## Code Mapping

| Domain element | Java | Module | Status |
|---|---|---|---|
| Semantic model | `SemanticModel` | semantic-graph-model | IMPLEMENTED |
| Concept | `Concept`, `ConceptKind` | semantic-graph-model | IMPLEMENTED |
| Attribute | `Attribute` | semantic-graph-model | IMPLEMENTED |
| Relationship | `Relationship` | semantic-graph-model | IMPLEMENTED |
| Business rule | `BusinessRule` | semantic-graph-model | IMPLEMENTED |
| Domain event | `EventType` | semantic-graph-model | IMPLEMENTED |
| Ontology | `owl.TurtleWriter` | semantic-graph-model | IMPLEMENTED |
| Semantic model compiler | `SemanticModelProcessor` | semantic-graph-processor | IMPLEMENTED |
| Semantic model generator | none yet | semantic-graph-processor | PLANNED |

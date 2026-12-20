# Semantic Model Model

The semantic model is the formal, logical blueprint of a subject area. Developers mark the domain-driven design classes of their application with the composer's annotations (aggregates, entities, value objects, concepts of the taxonomy, identities, attributes, relationships, domain events, and rules), and the build compiles them into the semantic model and publishes it as an OWL ontology that domain experts and ontology tools read. Later, the model's shape is generated from the specification itself.

The terms are defined in the [glossary](../glossary.md); the requirements are listed in the [feature](feature.md).

## The format of a domain model

The `model.md` of a client application is the input of `semantic-graph-maven-plugin`'s `generate` goal
(`generate-the-semantic-model-from-the-specification`, ADR-20). Its machine-read parts:

* **The ontology:** a line `` Ontology: `https://money-trail.example/ontology`, prefix `mt` ``.
* **`## Concepts`:** a table with the columns Concept, Kind, Identity, Attributes, Relationships, Broader, and
  Definition. `none` leaves a cell empty.

  | Column | Grammar | Example |
  |---|---|---|
  | Concept | a name in upper camel case | `Customer` |
  | Kind | `aggregate`, `aggregate, asynchronous writes`, `aggregate, append only`, `aggregate, append only, asynchronous writes`, `entity`, `value object`, or `concept` (taxonomy only) | `aggregate, asynchronous writes` |
  | Identity | `` `name`: DATATYPE ``, for an aggregate or an entity only | `` `transferId`: UUID `` |
  | Attributes | `` `name`: DATATYPE ``, with `, required`, `, aggregate version` for the version of an aggregate (`@AggregateVersion`, ADR-35), then `` , one of `<value>`, `<value>` `` for its allowed values with `` `<value>` (deprecated) `` for a value to remove later (ADR-44), then `, deprecated since <release>` and `, replaced by <member>` when it is deprecated for removal (ADR-23), separated by `;` | `` `amount`: DECIMAL, required; `ownerName`: TEXT, deprecated since 2, replaced by beneficialOwner `` |
  | Relationships | `` `name` one ``, `optional`, or `many`, then the target, with `, inverse name`, `, symmetric`, or `, transitive`, then `, deprecated since <release>` and `, replaced by <member>`, separated by `;` | `` `coOwnerOf` many Customer, symmetric `` |
  | Broader | concepts, separated by `,` | Account |
  | Definition | one sentence, in the words of the domain experts | An account held by a company. |

  The datatypes are TEXT, INTEGER, BIGINT, DECIMAL, DOUBLE, BOOLEAN, DATE, TIMESTAMP, UUID, and JSON.
* **`## Rules`:** entries `` * `dom~<rule>~1` on <Concept>: <statement> ``.
* **`## Events`:** a table with the columns Event, Aggregate, Version, and Fields (`` `name`: DATATYPE ``, separated
  by `;`); exactly one field, a TIMESTAMP, is marked `, recording time` (`@RecordedAt`), the time the client recorded
  the event. The base class of an aggregate with events gets `registerEvent(event)`, and its repository records the
  registered events with the aggregate's next save or delete.

Everything else in `model.md` is prose for people.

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
| Semantic model generator | `ModelGenerator`, `GenerateMojo`, `CheckMojo` | semantic-graph-maven-plugin | IMPLEMENTED |

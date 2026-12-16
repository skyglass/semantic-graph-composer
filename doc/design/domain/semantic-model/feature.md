# Semantic Model

`feat~semantic-model~1`

The semantic model is the formal, logical blueprint of a subject area. Developers mark the domain-driven design classes of their application with the composer's annotations (aggregates, entities, value objects, concepts of the taxonomy, identities, attributes, relationships, domain events, and rules), and the build compiles them into the semantic model and publishes it as an OWL ontology that domain experts and ontology tools read. Later, the model's shape is generated from the specification itself.

Status: proposed

Covers:
- `feat~semantic-graph-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~describe-the-domain-with-semantic-annotations~1`](requirements/describe-the-domain-with-semantic-annotations/requirement.md) Describe the Domain with Semantic Annotations | [semantic-model-compiler](requirements/describe-the-domain-with-semantic-annotations/semantic-model-compiler/scenarios.feature) |
| [`req~publish-the-semantic-model-as-an-ontology~1`](requirements/publish-the-semantic-model-as-an-ontology/requirement.md) Publish the Semantic Model as an Ontology | [ontology-exporter](requirements/publish-the-semantic-model-as-an-ontology/ontology-exporter/scenarios.feature) |
| [`req~generate-the-semantic-model-from-the-specification~1`](requirements/generate-the-semantic-model-from-the-specification/requirement.md) Generate the Semantic Model from the Specification | [semantic-model-generator](requirements/generate-the-semantic-model-from-the-specification/semantic-model-generator/scenarios.feature) |
| [`req~describe-concepts-with-synonyms-in-several-languages~1`](requirements/describe-concepts-with-synonyms-in-several-languages/requirement.md) Describe Concepts with Synonyms in Several Languages | [concept-describer](requirements/describe-concepts-with-synonyms-in-several-languages/concept-describer/scenarios.feature) |
| [`req~publish-one-ontology-module-per-bounded-context~1`](requirements/publish-one-ontology-module-per-bounded-context/requirement.md) Publish One Ontology Module per Bounded Context | [ontology-module-publisher](requirements/publish-one-ontology-module-per-bounded-context/ontology-module-publisher/scenarios.feature) |
| [`req~tag-aggregates-with-governed-concepts~1`](requirements/tag-aggregates-with-governed-concepts/requirement.md) Tag Aggregates with Governed Concepts | [concept-scheme-tagger](requirements/tag-aggregates-with-governed-concepts/concept-scheme-tagger/scenarios.feature) |
| [`req~validate-instance-data-with-shapes-from-the-ontology~1`](requirements/validate-instance-data-with-shapes-from-the-ontology/requirement.md) Validate Instance Data with Shapes from the Ontology | [shape-validator](requirements/validate-instance-data-with-shapes-from-the-ontology/shape-validator/scenarios.feature) |
| [`req~attach-governance-policies-to-concepts-and-attributes~1`](requirements/attach-governance-policies-to-concepts-and-attributes/requirement.md) Attach Governance Policies to Concepts and Attributes | [governance-policy-publisher](requirements/attach-governance-policies-to-concepts-and-attributes/governance-policy-publisher/scenarios.feature) |

Model: [model](model.md).

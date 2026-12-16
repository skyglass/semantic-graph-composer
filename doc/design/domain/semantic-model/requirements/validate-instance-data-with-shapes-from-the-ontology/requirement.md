# Validate Instance Data with Shapes from the Ontology

`req~validate-instance-data-with-shapes-from-the-ontology~1`

The semantic model must publish SHACL shapes derived from the ontology (datatypes, cardinalities, required attributes) and refuse instance data that violates them before a statement goes to SQL Gateway Composer, naming the instance, the concept, and the shape. The ontology keeps its open-world meaning; the shapes carry the closed-world checks.

Status: proposed

Covers:
- `feat~semantic-model~1`

Needs: scn

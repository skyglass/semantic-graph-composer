@pending
Feature: shape-validator
  The semantic model must publish SHACL shapes derived from the ontology (datatypes, cardinalities, required attributes) and refuse instance data that violates them before a statement goes to SQL Gateway Composer, naming the instance, the concept, and the shape. The ontology keeps its open-world meaning; the shapes carry the closed-world checks.

  @id:scn~semantic-model.shape-validator-derive-a-shape-from-a-functional-attribute~1
  # Covers: req~validate-instance-data-with-shapes-from-the-ontology~1
  Scenario: Derive a shape from a functional attribute
    Given the concept "Customer" with exactly one attribute "email" of type string
    When the build publishes the shapes
    Then the shape of "Customer" has sh:datatype xsd:string and sh:minCount 1 and sh:maxCount 1 for "email"

  @id:scn~semantic-model.shape-validator-refuse-an-instance-that-violates-its-shape-before-the-gateway~1
  # Covers: req~validate-instance-data-with-shapes-from-the-ontology~1
  Scenario: Refuse an instance that violates its shape before the gateway
    Given the customer "c-1" without an "email"
    When the client application saves "c-1"
    Then the save is refused with an error that names "c-1", "Customer", and the shape of "email"
    And no statement reaches the gateway

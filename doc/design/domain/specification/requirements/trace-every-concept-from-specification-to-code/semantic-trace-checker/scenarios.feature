@pending
Feature: semantic-trace-checker
  Every concept, attribute, relationship, and rule of the domain model must trace to its annotated Java member and to the scenarios that prove it, and the build must fail when the domain model and the semantic model the build compiled differ.

  @id:scn~specification.semantic-trace-checker-fails-on-a-concept-missing-in-the-code~1
  # Covers: req~trace-every-concept-from-specification-to-code~1
  Scenario: Fail on a concept of the domain model that the code lacks
    Given the domain model lists the aggregate "Invoice"
    And no class is annotated as the aggregate "Invoice"
    When the build checks the trace
    Then it fails with an error that names "Invoice" and its row in the domain model

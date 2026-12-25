Feature: semantic-trace-checker
  Every concept, attribute, relationship, and rule of the domain model must trace to its annotated Java member and to the scenarios that prove it, and the build must fail when the domain model and the semantic model the build compiled differ.

  @id:scn~specification.semantic-trace-checker-passes-when-the-domain-model-and-the-code-agree~1
  # Covers: req~trace-every-concept-from-specification-to-code~1
  # Needs: at
  Scenario: Pass when the domain model and the code agree
    Given the domain model lists the aggregate "Invoice" with identity "invoiceId"
    And the class "Invoice" is annotated as the aggregate "Invoice" with identity "invoiceId"
    When the build checks the trace
    Then it passes

  @id:scn~specification.semantic-trace-checker-fails-on-a-concept-missing-in-the-code~1
  # Covers: req~trace-every-concept-from-specification-to-code~1
  # Needs: at
  Scenario: Fail on a concept of the domain model that the code lacks
    Given the domain model lists the aggregate "Invoice"
    And no class is annotated as the aggregate "Invoice"
    When the build checks the trace
    Then it fails with an error that names "Invoice" and its row in the domain model

  @id:scn~specification.semantic-trace-checker-fails-on-an-annotated-member-the-domain-model-lacks~1
  # Covers: req~trace-every-concept-from-specification-to-code~1
  # Needs: at
  Scenario: Fail on an annotated member that the domain model lacks
    Given the domain model lists the aggregate "Invoice" with identity "invoiceId"
    And the class "Invoice" is annotated as the aggregate "Invoice" with identity "invoiceId" and the attribute "discount"
    When the build checks the trace
    Then it fails with an error that names "discount" and the class "Invoice"

  @id:scn~specification.semantic-trace-checker-fails-on-an-implemented-code-mapping-row-whose-type-is-missing~1
  # Covers: req~trace-every-concept-from-specification-to-code~1
  # Needs: at
  Scenario: Fail on an implemented row of the Code Mapping whose type the module lacks
    Given the Code Mapping of the domain model lists "Invoice ledger" as "IMPLEMENTED" by "InvoiceLedger" in the module "semantic-graph-billing"
    And the module "semantic-graph-billing" has no class "InvoiceLedger"
    When the build checks the trace
    Then it fails with an error that names "InvoiceLedger" and its row in the domain model

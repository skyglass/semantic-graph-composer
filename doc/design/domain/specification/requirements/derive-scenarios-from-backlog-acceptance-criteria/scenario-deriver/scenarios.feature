@pending
Feature: scenario-deriver
  Every acceptance criterion of a backlog issue must become one or more Gherkin scenarios of a requirement, written in the words of the semantic model, before the issue is implemented, and every concept, attribute, and relationship a scenario names must exist in the domain model.

  @id:scn~specification.scenario-deriver-derives-a-scenario-from-an-acceptance-criterion~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  Scenario: Derive a scenario from an acceptance criterion
    Given the backlog issue "place-an-order" has the acceptance criterion "A customer places an order for a product"
    When the developer derives its scenarios
    Then the requirement "place-an-order" has a scenario whose steps name the concepts "Customer", "Order", and "Product"

  @id:scn~specification.scenario-deriver-refuses-a-scenario-that-names-an-unknown-concept~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  Scenario: Refuse a scenario that names an unknown concept
    Given a scenario names the concept "Basket", which the domain model lacks
    When the build checks the specification
    Then it fails with an error that names "Basket" and the scenario

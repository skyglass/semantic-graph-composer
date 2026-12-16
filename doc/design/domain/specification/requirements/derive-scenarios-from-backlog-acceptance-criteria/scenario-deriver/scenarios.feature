Feature: scenario-deriver
  Every acceptance criterion of a backlog issue must become one or more Gherkin scenarios of a requirement, written in the words of the semantic model, before the issue is implemented, and every concept, attribute, and relationship a scenario names must exist in the domain model.

  @id:scn~specification.scenario-deriver-accepts-scenarios-that-cover-every-criterion-in-the-words-of-the-model~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  # Needs: at
  Scenario: Accept scenarios that cover every criterion in the words of the model
    Given the backlog issue "follow-the-money" has the acceptance criterion "Anna's payees are the same in SQL and in the graph"
    And the domain model has the concept "Account" with the relationship "paidTo"
    And a scenario "Answer who received money from Anna" names the criterion "follow-the-money/1" and uses "Account.paidTo"
    When the build checks the specification
    Then the check passes

  @id:scn~specification.scenario-deriver-refuses-an-acceptance-criterion-without-a-scenario~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  # Needs: at
  Scenario: Refuse an acceptance criterion without a scenario
    Given the backlog issue "follow-the-money" has the acceptance criterion "Anna's payees are the same in SQL and in the graph"
    And no scenario names a criterion
    When the build checks the specification
    Then the check fails with "E-SGR-SPEC-2" naming "follow-the-money/1"

  @id:scn~specification.scenario-deriver-refuses-a-competency-question-without-a-scenario~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  # Needs: at
  Scenario: Refuse a competency question without a scenario
    Given the backlog issue "follow-the-money" has the competency question "Which accounts received money from Anna?"
    And no scenario names a question
    When the build checks the specification
    Then the check fails with "E-SGR-SPEC-4" naming "follow-the-money/1"

  @id:scn~specification.scenario-deriver-refuses-a-scenario-that-uses-an-unknown-concept~1
  # Covers: req~derive-scenarios-from-backlog-acceptance-criteria~1
  # Needs: at
  Scenario: Refuse a scenario that uses an unknown concept
    Given the domain model has the concept "Account" with the relationship "paidTo"
    And a scenario "Pay from a wallet" uses "Wallet"
    When the build checks the specification
    Then the check fails with "E-SGR-SPEC-6" naming "Wallet" and "Pay from a wallet"

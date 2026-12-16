@pending
Feature: specification-studio
  The members of a workspace must see the canonical specification of the connected repository, at the deployed version and at the head of every branch: features, requirements, scenarios, bounded contexts and their context map, concepts with their kinds, attributes, relationships, taxonomy, rules, events, and deprecations, the ontology, the trace from criterion to code, and the process diagrams. They must edit it in the same view, and every edit becomes a commit on a branch with a pull request.

  @id:scn~workspaces.specification-studio-show-the-semantic-graph-of-the-deployed-version~1
  # Covers: req~view-and-edit-the-canonical-specification~1
  Scenario: Show the semantic graph of the deployed version
    Given the workspace "ada" runs version 5 of "ada/shop"
    When a member opens the specification studio
    Then they see every concept of version 5 with its relationships, the scenarios that name it, and the code that implements it

  @id:scn~workspaces.specification-studio-turn-an-edit-into-a-pull-request~1
  # Covers: req~view-and-edit-the-canonical-specification~1
  Scenario: Turn an edit into a pull request
    Given a member adds the attribute "email" to the concept "Customer" in the specification studio
    When they save the change
    Then a branch with the change to the model and a pull request are created in "ada/shop"
    And the studio shows the pull request's checks as they run

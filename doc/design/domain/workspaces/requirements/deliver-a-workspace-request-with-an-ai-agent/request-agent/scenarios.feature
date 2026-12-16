@pending
Feature: request-agent
  A workspace member must be able to describe a change in their own words; an AI agent then runs the delivery pipeline on the connected repository in an isolated sandbox up to a pull request (backlog issues, specification, code, migration), and the deployment follows only when a member merges it.

  @id:scn~workspaces.request-agent-turn-a-request-into-a-pull-request~1
  # Covers: req~deliver-a-workspace-request-with-an-ai-agent~1
  Scenario: Turn a request into a pull request
    Given the workspace "ada" is connected to "ada/shop"
    When a member writes "customers can give an email address"
    Then the agent opens a pull request with the backlog issue, the scenarios, the model change, the code, and the migration
    And nothing is deployed until a member merges it

  @id:scn~workspaces.request-agent-keep-the-agent-away-from-secrets-and-other-workspaces~1
  # Covers: req~deliver-a-workspace-request-with-an-ai-agent~1
  Scenario: Keep the agent away from secrets and other workspaces
    Given the agent runs a request of the workspace "ada"
    When it tries to read another workspace's repository or any secret
    Then the attempt is refused and recorded

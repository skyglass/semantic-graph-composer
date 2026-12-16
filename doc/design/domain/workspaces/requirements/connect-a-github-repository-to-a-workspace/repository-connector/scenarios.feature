@pending
Feature: repository-connector
  A workspace owner must connect one GitHub repository to the workspace by installing the studio's GitHub App on that repository only; the studio then receives every push of the default branch and every release tag, and works on the repository only with short-lived installation tokens.

  @id:scn~workspaces.repository-connector-connect-a-repository-through-the-github-app~1
  # Covers: req~connect-a-github-repository-to-a-workspace~1
  Scenario: Connect a repository through the GitHub App
    Given the workspace "ada" without a repository
    When its owner installs the studio's GitHub App on the repository "ada/shop"
    Then the workspace "ada" is connected to "ada/shop"
    And the studio stores no GitHub token

  @id:scn~workspaces.repository-connector-refuse-a-repository-already-connected-elsewhere~1
  # Covers: req~connect-a-github-repository-to-a-workspace~1
  Scenario: Refuse a repository already connected elsewhere
    Given the repository "ada/shop" is connected to the workspace "ada"
    When the owner of the workspace "bob" connects "ada/shop"
    Then the connection is refused with an error that names the repository

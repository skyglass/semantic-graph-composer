Feature: account-registrar
  At a person's first login to the workspace studio, the account registrar gives them a workspace of their own: a Keycloak group they own, a confidential client of the workspace whose tokens name its database role, and the provisioned schema and namespace.

  @id:scn~workspaces.account-registrar-register-an-account-at-the-first-login~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Register an account at the first login
    Given "ada@example.com" has signed up with Keycloak
    When "ada@example.com" logs in to the workspace studio for the first time
    Then "ada@example.com" is the owner and the only member of the group "/workspaces/ada"
    And the client "ws-ada-app" gives its tokens the database role "ws_ada"
    And the workspace "ada" has the schema "ws_ada" and the namespace "ws-ada"

  @id:scn~workspaces.account-registrar-give-a-second-person-of-the-same-name-the-next-free-name~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Give a second person of the same name the next free name
    Given "ada@example.com" has the workspace "ada"
    And "ada@example.org" has signed up with Keycloak
    When "ada@example.org" logs in to the workspace studio for the first time
    Then "ada@example.org" is the owner and the only member of the group "/workspaces/ada-2"
    And "ada@example.com" still owns only the workspace "ada"

  @id:scn~workspaces.account-registrar-create-nothing-at-a-later-login~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Create nothing at a later login
    Given "ada@example.com" has the workspace "ada"
    When "ada@example.com" logs in to the workspace studio again
    Then "ada@example.com" still owns only the workspace "ada"
    And no group or client of the realm changed

  @id:scn~workspaces.account-registrar-finish-a-registration-that-stopped~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Finish a registration that stopped
    Given the registration of "cy@example.com" stopped after each of its steps in turn
    When "cy@example.com" logs in again each time
    Then each time "cy@example.com" owns one workspace, with its client, its schema, and its namespace

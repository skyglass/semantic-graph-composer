Feature: workspace-isolator
  A workspace's application, schema, builds, agent runs, specification, and logs must be reachable only by the members of its account: the gateway login reaches only the workspace's schema, the namespace reaches no other namespace, and the address lets in only the account's members after they log in with Keycloak.

  @pending
  @id:scn~workspaces.workspace-isolator-refuse-another-account-at-the-application-s-address~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  Scenario: Refuse another account at the application's address
    Given "bob@example.com" is not a member of the workspace "ada"
    When he opens "https://ada.apps.<studio-domain>"
    Then he is refused after logging in

  @id:scn~workspaces.workspace-isolator-refuse-another-schema-through-the-gateway~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Refuse another schema through the gateway
    Given the application of the workspace "ada" is connected to the gateway
    When it reads the table "ws_bob.customer"
    Then the gateway refuses the statement with a permission error

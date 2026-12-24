Feature: workspace-isolator
  A workspace's application, schema, builds, agent runs, specification, and logs must be reachable only by the members of its account: the gateway login reaches only the workspace's schema, the namespace reaches no other namespace, and the address lets in only the account's members after they log in with Keycloak.

  @id:scn~workspaces.workspace-isolator-refuse-another-account-at-the-application-s-address~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Refuse another account at the application's address
    Given "gil@example.com" and "hal@example.com" have signed up with Keycloak
    And "gil@example.com" has logged in to the admin UI
    And "hal@example.com" has logged in to the admin UI
    When "hal@example.com" opens the address of the workspace "gil"
    Then "hal@example.com" is refused with 403 after logging in, and the gate refuses the session of "hal" at the address of "gil"

  @id:scn~workspaces.workspace-isolator-let-a-member-in-at-the-workspace-s-address~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Let a member in at the workspace's address
    Given "gil@example.com" and "hal@example.com" have signed up with Keycloak
    And "gil@example.com" has logged in to the admin UI
    When "gil@example.com" opens the address of the workspace "gil"
    Then the gate lets the requests to "gil" through, without the gate's cookie or the studio's session cookie

  @id:scn~workspaces.workspace-isolator-send-a-request-without-a-login-at-the-workspace-s-address-to-the-login~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Send a request without a login at the workspace's address to the login
    When a request without a login comes to the address of the workspace "gil"
    Then the gate sends a browser to the studio's login, and answers any other client 401

  @id:scn~workspaces.workspace-isolator-refuse-another-schema-through-the-gateway~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Refuse another schema through the gateway
    Given the application of the workspace "ada" is connected to the gateway
    When it reads the table "ws_bob.customer"
    Then the gateway refuses the statement with a permission error

  # Run with pods in WorkspaceStudioInstallationIT (Failsafe execution installed-studio, the daily CI).
  @installed-studio
  @id:scn~workspaces.workspace-isolator-keep-the-studio-to-its-allowed-traffic~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Keep the studio to its allowed traffic
    Given the chart "workspace-studio" is installed with its network policy naming Keycloak, the gateway, and the database
    When a pod in the studio's namespace connects to Keycloak, the gateway, the database, the cluster's API, and an address outside the cluster
    Then it reaches each of them but the address outside the cluster

  @installed-studio
  @id:scn~workspaces.workspace-isolator-keep-a-workspace-to-the-gateway-and-dns~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Keep a workspace to the gateway and DNS
    Given the workspace "gil" has its network policy
    When a pod in the namespace "ws-gil" connects to DNS, the gateway, the studio, the cluster's API, and an address outside the cluster
    Then it reaches only DNS and the gateway

  @installed-studio
  @id:scn~workspaces.workspace-isolator-let-only-the-ingress-controller-reach-a-workspace-and-the-studio~1
  # Covers: req~keep-every-workspace-to-its-own-account~1
  # Needs: at
  Scenario: Let only the ingress controller reach a workspace and the studio
    Given the workspace "gil" has its network policy and the studio its own
    When the ingress controller and a pod of another namespace connect to the workspace's application and the studio
    Then the ingress controller reaches both, and the pod of the other namespace neither

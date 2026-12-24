Feature: workspace-provisioner
  When a person registers with Keycloak in the workspace studio, they must receive a workspace account: a Keycloak group they own, a database schema of its own behind SQL Gateway Composer with a login role limited to that schema, a namespace of its own in the cluster for the application container, and an address of its own under the studio's domain that only the account's members can open.

  @pending
  @id:scn~workspaces.workspace-provisioner-provision-a-workspace-on-registration~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  Scenario: Provision a workspace on registration
    Given the person "ada@example.com" registers in the workspace studio
    When the workspace provisioner runs
    Then the workspace "ada" has the schema "ws_ada" behind the gateway, the namespace "ws-ada", and the address "https://ada.apps.<studio-domain>"
    And "ada@example.com" is the owner of the workspace "ada"

  @pending
  @id:scn~workspaces.workspace-provisioner-remove-everything-of-a-closed-workspace~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  Scenario: Remove everything of a closed workspace
    Given the workspace "ada" is closed by its owner
    When the workspace provisioner runs
    Then its namespace, its address, and its gateway login are removed
    And its schema is kept for the retention period and then dropped

  @id:scn~workspaces.workspace-provisioner-create-the-schema-the-role-and-the-namespace-of-a-workspace~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Create the schema, the role, and the namespace of a workspace
    Given the workspace "ada" is requested
    When the workspace provisioner runs
    Then the schema "ws_ada" exists, owned by the role "ws_ada"
    And the namespace "ws-ada" has its resource quota, its limit range, and its network policy
    And the namespace "ws-ada" keeps the client of the role "ws_ada"

  @id:scn~workspaces.workspace-provisioner-keep-a-workspace-to-its-own-schema~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Keep a workspace to its own schema
    Given the workspaces "ada" and "bob" are provisioned
    When "ada" logs in through the gateway with a token of the client its namespace keeps
    Then it creates, writes, and reads a table in its schema "ws_ada"
    And it is refused when it reads the schema "ws_bob"

  @id:scn~workspaces.workspace-provisioner-finish-a-provisioning-that-stopped~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Finish a provisioning that stopped
    Given the provisioning of the workspace "cy" stopped after each of its steps in turn
    When the workspace provisioner runs again each time
    Then the workspace "cy" is complete each time, and its token logs in through the gateway

  @id:scn~workspaces.workspace-provisioner-change-nothing-when-a-workspace-is-complete~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Change nothing when a workspace is complete
    Given the workspace "dan" is provisioned
    When the workspace provisioner runs again
    Then no object of the namespace "ws-dan" changed
    And a token of the client its namespace keeps still logs in through the gateway

  @id:scn~workspaces.workspace-provisioner-refuse-a-workspace-name-that-breaks-the-rules~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Refuse a workspace name that breaks the rules
    Given the workspace "Ada_1" is requested
    When the workspace provisioner runs
    Then it is refused with "E-SGR-WSP-1"
    And no schema, role, or namespace of it exists

  @id:scn~workspaces.workspace-provisioner-refuse-a-token-of-another-workspaces-client~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Refuse a token of another workspace's client
    Given the workspaces "ada" and "bob" are provisioned
    When a token of the client "ws-bob-app" logs in through the gateway as the role "ws_ada"
    Then the login is refused

  @id:scn~workspaces.workspace-provisioner-convert-a-workspace-of-an-earlier-version~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Convert a workspace of an earlier version
    Given the workspace "eve" was provisioned with a password by an earlier version
    When the workspace provisioner runs
    Then the role "ws_eve" has no password, and the namespace "ws-eve" keeps no Secret "workspace-login"
    And a token of the client its namespace keeps logs in through the gateway

  @id:scn~workspaces.workspace-provisioner-keep-the-studio-to-the-rights-of-its-chart~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Keep the studio to the rights of its chart
    Given the cluster has the service account, the cluster role, and its binding of the chart "workspace-studio"
    When the studio's service account creates a deployment in the namespace "sql-gateway-composer"
    Then the cluster refuses it as forbidden
    And the cluster refuses the studio's service account the list of the secrets of the namespace "kube-system"

  @id:scn~workspaces.workspace-provisioner-keep-the-studios-secrets-to-the-namespaces-of-workspaces~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Keep the studio's Secrets to the namespaces of workspaces
    Given the namespace "sql-gateway-composer" keeps the Secret "gateway-login"
    When the studio's service account reads, creates, and deletes a Secret in the namespaces "sql-gateway-composer" and "kube-system"
    Then the cluster refuses each of them as forbidden
    And the Secret "gateway-login" of the namespace "sql-gateway-composer" is unchanged

  @id:scn~workspaces.workspace-provisioner-finish-a-workspace-an-earlier-studio-provisioned~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  # Needs: at
  Scenario: Finish a workspace an earlier studio provisioned
    Given the workspace "fay" was provisioned with the rights of the earlier studio, which read Secrets
    When the workspace provisioner runs again
    Then no object of the namespace "ws-fay" changed
    And a token of the client its namespace keeps still logs in through the gateway

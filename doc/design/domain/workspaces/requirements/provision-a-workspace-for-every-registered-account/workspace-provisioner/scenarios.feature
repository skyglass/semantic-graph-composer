@pending
Feature: workspace-provisioner
  When a person registers with Keycloak in the workspace studio, they must receive a workspace account: a Keycloak group they own, a database schema of its own behind SQL Gateway Composer with a login role limited to that schema, a namespace of its own in the cluster for the application container, and an address of its own under the studio's domain that only the account's members can open.

  @id:scn~workspaces.workspace-provisioner-provision-a-workspace-on-registration~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  Scenario: Provision a workspace on registration
    Given the person "ada@example.com" registers in the workspace studio
    When the workspace provisioner runs
    Then the workspace "ada" has the schema "ws_ada" behind the gateway, the namespace "ws-ada", and the address "https://ada.apps.<studio-domain>"
    And "ada@example.com" is the owner of the workspace "ada"

  @id:scn~workspaces.workspace-provisioner-remove-everything-of-a-closed-workspace~1
  # Covers: req~provision-a-workspace-for-every-registered-account~1
  Scenario: Remove everything of a closed workspace
    Given the workspace "ada" is closed by its owner
    When the workspace provisioner runs
    Then its namespace, its address, and its gateway login are removed
    And its schema is kept for the retention period and then dropped

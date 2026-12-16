@pending
Feature: workspace-deployer
  Every verified version must be rolled out to the workspace's namespace without a pause: the first new container applies its Flyway migration to the workspace's schema through SQL Gateway Composer at startup, and the other containers follow, while the previous version keeps serving until the new one is ready.

  @id:scn~workspaces.workspace-deployer-roll-out-a-verified-version~1
  # Covers: req~migrate-and-redeploy-every-verified-version~1
  Scenario: Roll out a verified version
    Given the workspace "ada" runs version 4 with its schema at model version 4
    When version 5 is verified
    Then the schema "ws_ada" is at model version 5
    And "https://ada.apps.<studio-domain>" serves version 5 without a request failing during the rollout

  @id:scn~workspaces.workspace-deployer-keep-the-running-version-when-a-migration-fails~1
  # Covers: req~migrate-and-redeploy-every-verified-version~1
  Scenario: Keep the running version when a migration fails
    Given the workspace "ada" runs version 4
    When the migration of version 5 fails
    Then version 4 keeps serving
    And the workspace shows the failed migration with its log

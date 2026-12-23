Feature: workspace-viewer
  A person who logs in to the studio's admin UI sees their own workspace, and only theirs; the first login registers their account.

  @id:scn~workspaces.workspace-viewer-show-a-person-their-workspace-at-the-first-login~1
  # Covers: req~show-a-person-their-workspace~1
  # Needs: at
  Scenario: Show a person their workspace at the first login
    Given "fay@example.com" has signed up with Keycloak
    When "fay@example.com" logs in to the admin UI
    Then the admin UI shows the workspace "fay" with the schema "ws_fay", the namespace "ws-fay", the role "ws_fay", and the client "ws-fay-app"
    And it shows the gateway's URL and the address the application gets once the studio is installed
    And it shows no client secret

  @id:scn~workspaces.workspace-viewer-show-each-person-only-their-own-workspace~1
  # Covers: req~show-a-person-their-workspace~1
  # Needs: at
  Scenario: Show each person only their own workspace
    Given "gus@example.com" and "hal@example.com" have signed up with Keycloak
    And "gus@example.com" has logged in to the admin UI
    When "hal@example.com" logs in to the admin UI
    Then the admin UI shows the workspace "hal" and nothing of the workspace "gus"

  @id:scn~workspaces.workspace-viewer-send-a-request-without-a-login-to-keycloak~1
  # Covers: req~show-a-person-their-workspace~1
  # Needs: at
  Scenario: Send a request without a login to Keycloak
    When a request without a login asks the admin UI for its workspace
    Then the JSON answers 401, and the page sends the person to Keycloak's login

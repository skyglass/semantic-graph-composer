Feature: workspace-application
  A workspace's application keeps its connections through the gateway across the renewals of its client's tokens.

  @id:scn~workspaces.workspace-application-keep-running-statements-across-two-token-lifetimes~1
  # Covers: req~keep-a-workspace-applications-connections-alive~1
  # Needs: at
  Scenario: Keep running statements across two token lifetimes
    Given the workspace "ivy" whose client's tokens last 60 seconds
    When its application runs a statement every 5 seconds for 150 seconds
    Then no statement fails
    And its pool retired every connection before its token expired

  @id:scn~workspaces.workspace-application-refuse-a-disabled-clients-application-with-its-next-step~1
  # Covers: req~keep-a-workspace-applications-connections-alive~1
  # Needs: at
  Scenario: Refuse a disabled client's application with its next step
    Given the workspace "jon" whose client is disabled in Keycloak
    When its application opens a new connection twice
    Then the connection is refused with "E-SGR-SPR-27", SQLSTATE "28000", and the next step "FIX_DEPLOYMENT"
    And the token endpoint was asked once

  @id:scn~workspaces.workspace-application-keep-open-connections-while-the-token-endpoint-does-not-answer~1
  # Covers: req~keep-a-workspace-applications-connections-alive~1
  # Needs: at
  Scenario: Keep open connections while the token endpoint does not answer
    Given the application of the workspace "kit" has an open connection
    When the token endpoint stops answering until the kept token must be renewed
    Then the open connection still runs a statement
    And a new connection fails with "E-SGR-SPR-26" and SQLSTATE "08001", naming the client "ws-kit-app"

  @id:scn~workspaces.workspace-application-refuse-a-pool-lifetime-longer-than-the-tokens~1
  # Covers: req~keep-a-workspace-applications-connections-alive~1
  # Needs: at
  Scenario: Refuse a pool lifetime longer than the token's
    Given the workspace "lou" whose client's tokens last 60 seconds
    When its application starts with a pool lifetime of 2 hours
    Then it does not start, with "E-SGR-SPR-25"

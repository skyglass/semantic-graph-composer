@pending
Feature: version-verifier
  Every push to the connected repository's default branch must be built in an isolated build of its own and pass the standard checks of a canonical specification (unit and acceptance tests, architecture rules, the OpenFastTrace trace, coverage, vulnerability and secret scans, the specification format, and the safe model change rules) before it becomes a version that can be deployed.

  @id:scn~workspaces.version-verifier-verify-a-pushed-version~1
  # Covers: req~build-and-verify-every-pushed-version~1
  Scenario: Verify a pushed version
    Given the workspace "ada" is connected to "ada/shop"
    When a commit that passes every standard check is pushed to the default branch
    Then the version is verified, with its image, its semantic model, its migration, and its trace report

  @id:scn~workspaces.version-verifier-refuse-a-version-that-breaks-a-check~1
  # Covers: req~build-and-verify-every-pushed-version~1
  Scenario: Refuse a version that breaks a check
    Given the workspace "ada" is connected to "ada/shop"
    When a commit whose scenario fails is pushed to the default branch
    Then the version is refused with the failing check and its report
    And the deployed version keeps running

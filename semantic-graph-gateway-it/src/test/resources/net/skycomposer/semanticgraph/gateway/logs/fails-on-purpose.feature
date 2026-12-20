# Run only by GatewayLogsOfFailingTestsIT: a scenario that fails on purpose, so its report must name the gateway's log.
Feature: a scenario that fails on purpose

  Scenario: Fail on purpose
    Given a step that fails on purpose

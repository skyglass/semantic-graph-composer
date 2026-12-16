@pending
Feature: model-version-switcher
  A client application must switch to any new version of its semantic model through SQL Gateway Composer without a pause and without losing or doubling a write: the new client's Flyway applies its migration at startup while clients of the previous version keep writing. This holds for every version, breaking ones included, because a version removes only elements that the previous deployed version no longer uses (fixing the deprecations is the client's responsibility, and the build fails otherwise).

  @id:scn~persistence.model-version-switcher-roll-out-a-version-while-the-previous-one-keeps-writing~1
  # Covers: req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
  Scenario: Roll out a version while the previous one keeps writing
    Given clients of model version 4 write to the schema "shop" through the gateway
    And version 5 removes the attribute "Customer.name", deprecated in version 4 and no longer used by its client
    When a client of version 5 starts and applies its migration
    Then the writes of the version 4 clients, buffered ones included, are applied once each
    And the writes of the version 5 client are applied once each

  @id:scn~persistence.model-version-switcher-refuse-to-start-against-a-database-two-versions-ahead~1
  # Covers: req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
  Scenario: Refuse to start against a database two versions ahead
    Given the database of the schema "shop" is at model version 6
    When a client of model version 4 starts
    Then the start fails with an error that names both versions

Feature: model-version-switcher
  A client application must switch to any new release of its semantic model through SQL Gateway Composer without a pause and without losing or doubling a write: the new client's Flyway applies its migration at startup while clients of the previous release keep writing. This holds for every release, breaking ones included, because a release removes only elements that the previous deployed release no longer uses, and that release's statements no longer name them (fixing the deprecations is the client's responsibility, and the build fails otherwise). A client starts against a database of its own release or the next one, and refuses one two or more releases ahead.

  @gateway
  @id:scn~persistence.model-version-switcher-roll-out-a-version-while-the-previous-one-keeps-writing~1
  # Covers: req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
  # Needs: at
  Scenario: Roll out a release while the previous one keeps writing
    Given clients of release 2 write subscribers asynchronously and notices synchronously through the gateway
    And release 3 removes the attribute "Subscriber.nickname", deprecated in release 2 and no longer used by its client
    When a client of release 3 starts and applies its migration while they write
    Then every write of the release 2 clients, buffered and resent ones included, is applied once
    And every write of the release 3 client is applied once

  @gateway
  @id:scn~persistence.model-version-switcher-refuse-to-start-against-a-database-two-versions-ahead~1
  # Covers: req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
  # Needs: at
  Scenario: Refuse to start against a database two releases ahead
    Given the database of the schema is at release 3
    When a client of release 1 starts
    Then the start fails with the error "E-SGR-SPR-6", which names the releases 1 and 3

  @gateway
  @id:scn~persistence.model-version-switcher-migrates-once-when-two-clients-start-together~1
  # Covers: req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1
  # Needs: at
  Scenario: Migrate once when two clients of a release start together
    Given the database of the schema is at release 1
    When two clients of release 2 start at the same time
    Then the migration of release 2 is applied once

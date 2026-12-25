Feature: connection-detector
  The repositories tell at start whether their data source reaches SQL Gateway Composer or the database itself: a jdbc:sgc: URL is the gateway; on another URL one probe, the gateway's own command SHOW GATEWAY SCHEMAS, which the database refuses with the SQLSTATE 42601, tells them apart. A configured connection that disagrees refuses the start. On the database, every aggregate is written synchronously, with its version checked at the save, and one warning names the aggregates whose asynchronous writes became synchronous.

  @gateway
  @id:scn~persistence.connection-detector-tells-the-gateway-from-the-database~1
  # Covers: req~switch-between-the-gateway-and-the-databases-own-driver~1
  # Needs: at
  Scenario Outline: Tell the gateway from the database by one probe
    When the repositories start on <connection>
    Then they write through <kind>

    Examples:
      | connection                          | kind         |
      | the database's own driver           | the database |
      | the gateway's PostgreSQL protocol   | the gateway  |
      | the gateway's own driver            | the gateway  |

  @gateway
  @id:scn~persistence.connection-detector-writes-asynchronous-aggregates-synchronously-on-the-database~1
  # Covers: req~switch-between-the-gateway-and-the-databases-own-driver~1
  # Needs: at
  Scenario: Write an aggregate with asynchronous writes synchronously on the database
    Given the aggregate "Wallet" with asynchronous writes and a version
    When the repositories start on the database's own driver
    Then they warn once with "W-SGR-SPR-1" naming "Wallet"
    When the application saves the wallet "w-1" holding 10
    Then finding "w-1" at once gives 10 at version 1, and no statement carried the gateway's marker
    And a save of a stale copy of "w-1" fails with "E-SGR-SPR-2" naming "Wallet" and "w-1"

  @gateway
  @id:scn~persistence.connection-detector-refuses-a-configured-connection-that-disagrees~1
  # Covers: req~switch-between-the-gateway-and-the-databases-own-driver~1
  # Needs: at
  Scenario: Refuse a configured connection that disagrees with the data source
    Given the setting "semantic-graph.connection" is "gateway"
    When the repositories start on the database's own driver
    Then the start fails with "E-SGR-SPR-28" naming "gateway" and "database"

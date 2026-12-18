Feature: see-who-booked-a-transfer
  An auditor must be able to see who booked a transfer and when, from its recorded fact "money transferred", also
  when the transfer was written asynchronously.

  # Implemented by: demonstrate-a-client-application-generated-from-its-backlog
  @pending
  @id:scn~see-who-booked-a-transfer.names-the-clerk-and-the-moment~1
  # Covers: req~see-who-booked-a-transfer~1
  # Criterion: see-who-booked-a-transfer/1
  # Uses: Transfer, Transfer.bookedAt
  Scenario: Name the clerk and the moment of a transfer
    Given the clerk "teller_1" booked the transfer of 300 from "MT-01" to "MT-02" at "2026-12-18T09:00:00Z"
    When the auditor asks for the trail of that transfer
    Then the trail names "teller_1" and "2026-12-18T09:00:00Z" from the fact "money transferred"
    And it does not name the gateway's apply login

Feature: flag-suspicious-transfers
  The bank must flag every account of a ring: transfers that come back to the account they started from within 30
  days.

  # Implemented by: follow-transitive-relationships-with-recursive-sql
  @pending
  @id:scn~flag-suspicious-transfers.flags-a-ring~1
  # Covers: req~flag-suspicious-transfers~1
  # Criterion: flag-suspicious-transfers/1
  # Uses: Transfer.source, Transfer.target, Transfer.bookedAt, Account
  Scenario: Flag a ring of three accounts
    Given transfers from "MT-01" to "MT-02", from "MT-02" to "MT-03", and from "MT-03" to "MT-01" within 10 days
    When the bank looks for rings
    Then "MT-01", "MT-02", and "MT-03" are flagged
    And no other account is flagged

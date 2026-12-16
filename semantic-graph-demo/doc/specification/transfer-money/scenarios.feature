Feature: transfer-money
  A customer must be able to send money from one account to another; the transfer is written asynchronously through
  the gateway and takes effect once, even when it is resent.

  # Implemented by: write-aggregates-asynchronously-with-idempotency-keys
  @pending
  @id:scn~transfer-money.books-a-transfer~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/1
  # Uses: Transfer.amount, Transfer.source, Transfer.target, Account.balance
  Scenario: Book a transfer
    Given the account "MT-01" holds 1000 and "MT-02" holds 0
    When 300 are transferred from "MT-01" to "MT-02"
    Then "MT-01" holds 700 and "MT-02" holds 300
    And the fact "money transferred" is recorded once

  # Implemented by: write-aggregates-asynchronously-with-idempotency-keys
  @pending
  @id:scn~transfer-money.takes-a-resent-transfer-once~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/2
  # Uses: Transfer, Account.balance
  Scenario: Take a resent transfer once
    Given the transfer of 300 from "MT-01" to "MT-02" was sent and its answer was lost
    When the client sends it again
    Then "MT-02" holds 300

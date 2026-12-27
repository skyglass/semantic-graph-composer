Feature: transfer-money
  A customer must be able to send money from one account to another; the transfer is written asynchronously through
  the gateway and takes effect once, even when it is resent.

  @demo-step-1
  @id:scn~transfer-money.books-a-transfer~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/1
  # Uses: Transfer.amount, Transfer.source, Transfer.target, Account.balance
  # Needs: at
  Scenario: Book a transfer
    Given the account "MT-01" holds 1000 and "MT-02" holds 0
    When 300 are transferred from "MT-01" to "MT-02"
    Then "MT-01" holds 700 and "MT-02" holds 300

  @demo-step-1 @gateway-only
  @id:scn~transfer-money.takes-a-resent-transfer-once~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/2
  # Uses: Transfer, Account.balance
  # Needs: at
  Scenario: Take a resent transfer once
    Given the account "MT-01" holds 1000 and "MT-02" holds 0
    And the transfer of 300 from "MT-01" to "MT-02" was sent and its answer was lost
    When the client sends it again
    Then "MT-01" holds 700 and "MT-02" holds 300

  @demo-step-6 @gateway-only
  @id:scn~transfer-money.books-again-a-transfer-refused-as-stale~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/3
  # Uses: Transfer, Account.balance
  # Needs: at
  Scenario: Book again a transfer refused as stale
    Given the account "MT-01" holds 1000 and "MT-02" holds 0
    And two clerks read "MT-01" and each books 300 from "MT-01" to "MT-02"
    When the second booking is refused with "E-SGR-SPR-7" because "MT-01" changed
    And its clerk reads the accounts again and books again
    Then "MT-01" holds 400 and "MT-02" holds 600

  @demo-step-6
  @id:scn~transfer-money.books-every-transfer-once-under-load~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/3
  # Uses: Transfer, Account.balance
  # Needs: at
  Scenario: Book every transfer once under load
    Given the account "MT-01" holds 100000 and "MT-02" holds 0
    When two clerks book 50 transfers of 10 each from "MT-01" to "MT-02" at once
    Then every one of the 100 transfers is booked exactly once
    And "MT-01" holds 99000 and "MT-02" holds 1000

  @database-only
  @id:scn~transfer-money.refuses-a-stale-booking-at-its-save-on-the-database~1
  # Covers: req~transfer-money~1
  # Criterion: transfer-money/3
  # Uses: Transfer, Account.balance
  # Needs: at
  Scenario: Refuse a stale booking at its save on the database's own driver
    Given the account "MT-01" holds 1000 and "MT-02" holds 0
    And two clerks read "MT-01" and each books 300 from "MT-01" to "MT-02"
    When the second booking is refused at its save with "E-SGR-SPR-2" because "MT-01" changed
    And its clerk reads the accounts again and books again
    Then "MT-01" holds 400 and "MT-02" holds 600
    And the start warned with "W-SGR-SPR-1" naming "Account" and "Transfer"

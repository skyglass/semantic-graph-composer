Feature: serve-money-trail-over-http
  A clerk must be able to open accounts and book transfers through Money Trail's service, which runs one release of
  the semantic model; an instance of a new release starts beside the old one and migrates without stopping it.

  @service @release-one
  @id:scn~serve-money-trail-over-http.opens-an-account~1
  # Covers: req~serve-money-trail-over-http~1
  # Criterion: serve-money-trail-over-http/1
  # Uses: Account.accountNumber, Account.balance
  # Needs: at
  Scenario: Open an account through the service
    Given Money Trail's service of release "2" runs
    When the clerk opens the account "MT-21" with 100 through the service
    Then the service answers 201 and the account "MT-21" holds 100

  @service @release-one @gateway-only
  @id:scn~serve-money-trail-over-http.books-a-resent-transfer-once~1
  # Covers: req~serve-money-trail-over-http~1
  # Criterion: serve-money-trail-over-http/2
  # Uses: Transfer, Transfer.amount, Account.balance
  # Needs: at
  Scenario: Book a resent transfer once through the service
    Given Money Trail's service of release "2" runs
    And the clerk opened the accounts "MT-21" with 100 and "MT-22" with 0 through the service
    When the clerk sends the transfer of 30 from "MT-21" to "MT-22" twice with the same identity
    Then the service answers 200 both times
    And it stores the transfer once, and "MT-21" holds 70

  @service @release-one @gateway-only
  @id:scn~serve-money-trail-over-http.refuses-a-transfer-at-release-one~1
  # Covers: req~serve-money-trail-over-http~1
  # Criterion: serve-money-trail-over-http/3
  # Uses: Transfer, Transfer.version
  # Needs: at
  Scenario: Refuse a transfer at release 1
    Given Money Trail's service of release "1" runs
    And the clerk opened the accounts "MT-21" with 100 and "MT-22" with 0 through the service
    When the clerk sends the transfer of 30 from "MT-21" to "MT-22"
    Then the service answers 409 naming "E-SGR-SPR-14"

  @service @release-one
  @id:scn~serve-money-trail-over-http.starts-release-two-beside-release-one~1
  # Covers: req~serve-money-trail-over-http~1
  # Criterion: serve-money-trail-over-http/4
  # Uses: Account, Account.version, Transfer
  # Needs: at
  Scenario: Start release 2 beside release 1 while release 1 keeps writing
    Given Money Trail's service of release "1" runs
    And the clerk opened the accounts "MT-21" with 100 and "MT-22" with 0 through the service
    And release 1 keeps opening accounts
    When an instance of release "2" starts beside it
    Then the instance of release 2 answers release "2"
    And every account release 1 acknowledged is found
    And release 2 books the transfer of 30 from "MT-21" to "MT-22" once

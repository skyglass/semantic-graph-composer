Feature: use-money-trail-in-the-browser
  A clerk must be able to use Money Trail in the browser: open accounts, send transfers and see whether they were
  booked, read balances and reports, and see which release answered; only the clerk's own machine reaches it until the
  login exists.

  @service @release-one
  @id:scn~use-money-trail-in-the-browser.serves-the-page-on-the-services-endpoints~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/1
  # Uses: Account, Transfer
  # Needs: at
  Scenario: Serve the page on the service's endpoints
    Given Money Trail's service of release "2" runs
    When the clerk opens the page
    Then the page lets the clerk open an account, send a transfer, look up a balance, and read a report
    And every action of the page calls an endpoint of the service

  @service @release-one
  @id:scn~use-money-trail-in-the-browser.shows-a-transfer-pending-until-it-is-booked~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/2
  # Uses: Transfer
  # Needs: at
  Scenario: Show a transfer as pending until it is booked
    Given Money Trail's service of release "2" runs
    And the clerk opened the accounts "MT-31" with 100 and "MT-32" with 0 through the service
    When the clerk asks for a transfer the bank does not store yet
    Then the service answers that it stores it 0 times, which the page shows as pending
    And once the clerk sent it, the service answers that it stores it once, which the page shows as booked

  @service @release-one @gateway-only
  @id:scn~use-money-trail-in-the-browser.shows-the-reason-of-a-refused-transfer~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/2
  # Uses: Transfer
  # Needs: at
  Scenario: Show the reason of a refused transfer
    Given Money Trail's service of release "1" runs
    And the clerk opened the accounts "MT-31" with 100 and "MT-32" with 0 through the service
    When the clerk sends the transfer of 30 from "MT-31" to "MT-32"
    Then the service answers 409 naming "E-SGR-SPR-14"
    And the page shows the reason of a refusal

  @service @release-one
  @id:scn~use-money-trail-in-the-browser.names-the-release-that-answered~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/3
  # Uses: Account
  # Needs: at
  Scenario: Name the release that answered
    Given Money Trail's service of release "1" runs
    When an instance of release "2" starts beside it
    Then the page of each instance names the release it answers: "1" and "2"

  @service @release-one
  @id:scn~use-money-trail-in-the-browser.answers-the-reports-come-with-release-two~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/4
  # Uses: Transfer
  # Needs: at
  Scenario: Answer that the reports come with release 2
    Given Money Trail's service of release "1" runs
    When the clerk reads the report "monthly-cash-flow"
    Then the service answers 409 naming "release 2"

  @service @release-one
  @id:scn~use-money-trail-in-the-browser.refuses-a-write-from-another-site~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/5
  # Uses: Account
  # Needs: at
  Scenario: Refuse a write from another site
    Given Money Trail's service of release "2" runs
    When a page of "https://elsewhere.example" sends a form-encoded account "MT-33"
    Then the service answers 415
    And it does not allow "https://elsewhere.example" to send a write
    And the bank has no account "MT-33"

  @build
  @id:scn~use-money-trail-in-the-browser.publishes-money-trail-on-this-machine-only~1
  # Covers: req~use-money-trail-in-the-browser~1
  # Criterion: use-money-trail-in-the-browser/6
  # Uses: Account
  # Needs: at
  Scenario: Publish Money Trail on this machine only
    Given the local deployment
    Then Money Trail's port is published on "127.0.0.1" only

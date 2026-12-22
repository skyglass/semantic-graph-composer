Feature: clean-up-and-rebuild-the-demo-data
  A presenter must be able to start a demo of Money Trail from known data: clean up deletes every account and transfer,
  rebuild writes the sample accounts and transfers again through the gateway, as often as needed; only a deployment
  that turned the tools on offers them.

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.rebuilds-the-sample-data~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/1
  # Uses: Account, Transfer
  # Needs: at
  Scenario: Rebuild the sample data
    Given Money Trail's service of release "2" runs with its data tools on
    When the presenter rebuilds the data
    Then the service opened 5 accounts and booked 8 transfers
    And the first sample account holds 1955
    And the report "monthly-cash-flow" has rows

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.rebuilds-again-under-new-numbers~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/2
  # Uses: Account, Transfer
  # Needs: at
  Scenario: Rebuild again under new account numbers
    Given Money Trail's service of release "2" runs with its data tools on
    And the presenter rebuilt the data
    When the presenter rebuilds the data
    Then the service opened 5 accounts and booked 8 transfers
    And no account of the first rebuild is found

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.cleans-up-the-data~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/3
  # Uses: Account, Transfer
  # Needs: at
  Scenario: Clean up the data
    Given Money Trail's service of release "2" runs with its data tools on
    And the presenter rebuilt the data
    When the presenter cleans up the data
    Then no account of the rebuild is found
    And the report "monthly-cash-flow" has no rows

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.rebuilds-accounts-only-at-release-one~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/4
  # Uses: Account
  # Needs: at
  Scenario: Rebuild the accounts only at release 1
    Given Money Trail's service of release "1" runs with its data tools on
    When the presenter rebuilds the data
    Then the service opened 5 accounts and booked 0 transfers

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.offers-no-tools-unless-turned-on~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/5
  # Uses: Account
  # Needs: at
  Scenario: Offer no data tools unless the deployment turned them on
    Given Money Trail's service of release "2" runs
    When the presenter cleans up the data
    Then the service answers 404
    And the service says its data tools are off, so the page shows none

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.shows-the-tools-behind-a-toggle~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/5
  # Uses: Account
  # Needs: at
  Scenario: Show the data tools behind a toggle
    Given Money Trail's service of release "2" runs with its data tools on
    When the clerk opens the page
    Then the service says its data tools are on
    And the page has the buttons "clean-up-data" and "rebuild-data" behind the toggle "show-data-tools"

  @service @release-one
  @id:scn~clean-up-and-rebuild-the-demo-data.refuses-a-rebuild-from-another-site~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/6
  # Uses: Account
  # Needs: at
  Scenario: Refuse a rebuild from another site
    Given Money Trail's service of release "2" runs with its data tools on
    When a page of "https://elsewhere.example" sends a form-encoded rebuild
    Then the service answers 415

  @build
  @id:scn~clean-up-and-rebuild-the-demo-data.turns-the-tools-on-in-the-local-deployment-only-when-asked~1
  # Covers: req~clean-up-and-rebuild-the-demo-data~1
  # Criterion: clean-up-and-rebuild-the-demo-data/7
  # Uses: Account
  # Needs: at
  Scenario: Turn the tools on in the local deployment only when asked
    Given the local deployment
    Then every Money Trail instance takes its data tools from "MONEY_TRAIL_DEMO_DATA", off by default

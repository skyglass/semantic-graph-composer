Feature: name-the-owners-of-the-sample-accounts
  A presenter who rebuilds Money Trail's sample data reads reports that name every account's beneficial owner, a person
  or a company with a made-up name, instead of "no owner".

  @pending
  @id:scn~name-the-owners-of-the-sample-accounts.rebuilds-owners-with-the-accounts~1
  # Covers: req~name-the-owners-of-the-sample-accounts~1
  # Criterion: name-the-owners-of-the-sample-accounts/1
  # Uses: Customer, Account
  Scenario: Rebuild the owners with the sample accounts
    Given Money Trail's service of release "2" runs with its data tools on
    When the presenter rebuilds the data
    Then every sample account is owned by one sample customer

  @pending
  @id:scn~name-the-owners-of-the-sample-accounts.reports-name-the-owners~1
  # Covers: req~name-the-owners-of-the-sample-accounts~1
  # Criterion: name-the-owners-of-the-sample-accounts/2
  # Uses: Customer, Account, Transfer
  Scenario: The reports name the owners after a rebuild
    Given Money Trail's service of release "2" runs with its data tools on
    And the presenter rebuilt the data
    When the presenter reads the report "monthly-cash-flow"
    Then no row names "no owner"

  @pending
  @id:scn~name-the-owners-of-the-sample-accounts.cleans-up-the-owners~1
  # Covers: req~name-the-owners-of-the-sample-accounts~1
  # Criterion: name-the-owners-of-the-sample-accounts/3
  # Uses: Customer
  Scenario: Clean up deletes the owners too
    Given Money Trail's service of release "2" runs with its data tools on
    And the presenter rebuilt the data
    When the presenter cleans up the data
    Then no customer is found

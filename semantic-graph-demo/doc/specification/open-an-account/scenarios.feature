Feature: open-an-account
  A customer must be able to open a personal or business account, alone or together with another customer.

  # Implemented by: demonstrate-a-client-application-generated-from-its-backlog
  @pending
  @id:scn~open-an-account.opens-a-personal-account~1
  # Covers: req~open-an-account~1
  # Criterion: open-an-account/1
  # Uses: Customer.fullName, Customer.owns, Account.kind
  Scenario: Open a personal account
    Given the customer "Anna Weiss" has no account
    When she opens the personal account "MT-01"
    Then "MT-01" is a personal account owned by "Anna Weiss"

  # Implemented by: follow-inverse-and-symmetric-relationships-in-queries
  @pending
  @id:scn~open-an-account.finds-business-accounts-as-accounts~1
  # Covers: req~open-an-account~1
  # Criterion: open-an-account/2
  # Uses: BusinessAccount, Account
  Scenario: Find a business account as an account
    Given the business account "MT-09" of "Lumen Ltd"
    When the bank asks for every account of "Lumen Ltd"
    Then the answer includes "MT-09"

  # Implemented by: follow-inverse-and-symmetric-relationships-in-queries
  @pending
  @id:scn~open-an-account.co-ownership-holds-both-ways~1
  # Covers: req~open-an-account~1
  # Criterion: open-an-account/3
  # Uses: Customer.coOwnerOf
  Scenario: Co-ownership holds in both directions
    Given "Anna Weiss" is a co-owner of "Ben Okafor"
    When the bank asks whose co-owner "Ben Okafor" is
    Then the answer is "Anna Weiss"

Feature: follow-the-money
  An investigator must be able to ask where a customer's money went in the words of the bank, and get the same answer
  from SQL and from the graph.

  @demo-step-2
  @id:scn~follow-the-money.answers-one-hop-in-sql-and-in-cypher~1
  # Covers: req~follow-the-money~1
  # Criterion: follow-the-money/1
  # Question: follow-the-money/1
  # Uses: Customer.fullName, Customer.owns, Account.paidTo
  # Needs: at
  Scenario: Answer who received money from Anna in SQL and in Cypher
    Given "Anna Weiss" owns the account "MT-01" and "Ben Okafor" owns "MT-02"
    And "MT-01" paid money to "MT-02" and "MT-03", and "MT-02" paid money to "MT-04"
    When the bank asks which accounts received money from "Anna Weiss"
    Then SQL answers "MT-02" and "MT-03"
    And Cypher answers the same accounts

  # Implemented by: follow-transitive-relationships-with-recursive-sql
  @pending
  @id:scn~follow-the-money.follows-the-trail-through-others~1
  # Covers: req~follow-the-money~1
  # Criterion: follow-the-money/2
  # Question: follow-the-money/2
  # Uses: Customer.owns, Account.paidTo
  Scenario: Follow the money directly or through others
    Given "MT-01" paid money to "MT-02", and "MT-02" paid money to "MT-04"
    When the bank asks which accounts received money from "Anna Weiss" directly or through others
    Then SQL and Cypher both answer "MT-02", "MT-03", and "MT-04"

@pending
Feature: analytical-state-reader
  An analyst must query the current state and the state as of any past time of every concept with SQL in the analytical PostgreSQL database, and follow the relationships of the semantic model across that history in the property graph.

  @id:scn~analytics.analytical-state-reader-answers-the-state-as-of-a-past-time~1
  # Covers: req~query-current-state-and-history-in-the-analytical-database~1
  Scenario: Answer the state of a concept as of a past time
    Given the order "o-1" changed its total at 10:00 and at 11:00
    When the analyst asks for the total of "o-1" as of 10:30
    Then the answer is the total written at 10:00

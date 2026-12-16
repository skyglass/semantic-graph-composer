@pending
Feature: transitive-query-translator
  A semantic query that follows a transitive relationship must also translate into a recursive SQL query over the relational schema, so that a database without a graph extension answers it, with a bound on the depth that the client application sets.

  @id:scn~translation.transitive-query-translator-translates-a-transitive-relationship-into-a-recursive-query~1
  # Covers: req~follow-transitive-relationships-with-recursive-sql~1
  Scenario: Translate a transitive relationship into a recursive query
    Given the aggregate "Category" with the transitive relationship "partOf" to one "Category"
    When the query from "Category" following "partOf" is translated into SQL with the depth bound 10
    Then the SQL is a recursive query over "category"."part_of_id" that stops after 10 steps

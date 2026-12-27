Feature: semantic-query-translator
  A client application must be able to ask one question in the words of the semantic model (start at a concept, filter by attributes, follow relationships, select attributes) and get it as SQL over the relational schema and as openCypher over the property graph, with the same filters as parameters and the same result columns; a relationship followed over any number of steps is answered by both.

  @id:scn~translation.semantic-query-translator-translates-a-path-query-into-sql-joins~1
  # Covers: req~translate-a-semantic-query-into-sql-and-cypher~1
  # Needs: at
  Scenario: Translate a path query into SQL joins
    Given the shop model where a "Customer" placed many "Order" and an "Order" contains many "Product"
    And the query starts at "Customer" where "fullName" is "Ada"
    And the query follows "placed" and then "contains"
    And the query selects "title"
    When the query is translated into SQL
    Then the SQL joins "customer" through "customer_placed" to "order" and through "order_contains" to "product"
    And it filters the column "full_name" of "customer" with the parameter "Ada" and selects "title"

  @id:scn~translation.semantic-query-translator-translates-a-path-query-into-a-cypher-pattern~1
  # Covers: req~translate-a-semantic-query-into-sql-and-cypher~1
  # Needs: at
  Scenario: Translate the same path query into a Cypher pattern
    Given the shop model where a "Customer" placed many "Order" and an "Order" contains many "Product"
    And the query starts at "Customer" where "fullName" is "Ada"
    And the query follows "placed" and then "contains"
    And the query selects "title"
    When the query is translated into Cypher
    Then the Cypher matches "(n0:Customer)-[:PLACED]->(n1:Order)-[:CONTAINS]->(n2:Product)"
    And it filters "n0.fullName = $p0" with "p0" equal to "Ada" and returns "n2.title AS title"

  @id:scn~translation.semantic-query-translator-follows-a-transitive-relationship-in-sql-and-in-the-graph~1
  # Covers: req~translate-a-semantic-query-into-sql-and-cypher~1
  # Needs: at
  Scenario: Follow a transitive relationship in SQL and in the graph
    Given the aggregate "Category" with identity "categoryId" and attribute "title" of type "TEXT"
    And the transitive relationship "partOf" from "Category" to one "Category"
    And the query starts at "Category" where "title" is "Espresso"
    And the query follows "partOf"
    And the query selects "title"
    When the query is translated into SQL and into Cypher
    Then the SQL is a recursive query over "category"."part_of_id" that keeps the reached identities with "UNION"
    And the Cypher matches "(n0:Category)-[:PART_OF*1..]->(n1:Category)"

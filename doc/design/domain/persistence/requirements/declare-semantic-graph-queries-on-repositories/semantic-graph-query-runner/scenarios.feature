@pending
Feature: semantic-graph-query-runner
  A client application must be able to declare a read of its data as a method of the library's own repository, written in a semantic graph query language in the words of its ontology (concepts, relationships, attributes) instead of raw SQL, checked against the semantic model when the application starts, and answered interchangeably from the relational schema, the property graph, or the analytical database; the same language queries the semantic model itself.

  @id:scn~persistence.semantic-graph-query-runner-answers-a-declared-query-from-sql-and-the-graph-alike~1
  # Covers: req~declare-semantic-graph-queries-on-repositories~1
  Scenario: Answer a declared query from SQL and from the graph alike
    Given the repository of "Customer" declares the method "productsOrderedBy" with the query "MATCH (c:Customer)-[:placed]->(o:Order)-[:contains]->(p:Product) WHERE c.fullName = $fullName RETURN p.name"
    When the client application calls it with the full name "Ada", once from the relational schema and once from the property graph
    Then both answer the names of the products of every order Ada placed, in the same columns

  @id:scn~persistence.semantic-graph-query-runner-refuses-an-unknown-relationship-at-startup~1
  # Covers: req~declare-semantic-graph-queries-on-repositories~1
  Scenario: Refuse a declared query with an unknown relationship at startup
    Given the repository of "Customer" declares a method with the query "MATCH (c:Customer)-[:bought]->(p:Product) RETURN p.name"
    When the application starts
    Then the start fails with an error that names the method, "bought", and the relationships of "Customer"

  @id:scn~persistence.semantic-graph-query-runner-refuses-a-query-that-writes~1
  # Covers: req~declare-semantic-graph-queries-on-repositories~1
  Scenario: Refuse a declared query that writes
    Given the repository of "Customer" declares a method with the query "MATCH (c:Customer) SET c.fullName = 'Bob'"
    When the application starts
    Then the start fails with an error that names the method and says a declared query only reads

  @id:scn~persistence.semantic-graph-query-runner-queries-the-semantic-model-in-the-same-language~1
  # Covers: req~declare-semantic-graph-queries-on-repositories~1
  Scenario: Query the semantic model in the same language
    Given the semantic model in which a "Customer" "placed" an "Order"
    When the client application asks "MATCH (c:Concept {name: 'Customer'})-[r:Relationship]->(t:Concept) RETURN r.name, t.name"
    Then it answers "placed" and "Order"

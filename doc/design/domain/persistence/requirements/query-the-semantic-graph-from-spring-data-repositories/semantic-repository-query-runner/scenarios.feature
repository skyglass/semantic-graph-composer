@pending
Feature: semantic-repository-query-runner
  A Spring Data JPA repository of an aggregate must be able to declare semantic queries as methods, answered from the relational schema or the property graph, with the concepts, attributes, and relationships checked against the semantic model when the application starts.

  @id:scn~persistence.semantic-repository-query-runner-answers-a-declared-path-query~1
  # Covers: req~query-the-semantic-graph-from-spring-data-repositories~1
  Scenario: Answer a path query declared on a repository method
    Given the repository of "Customer" declares the method "productsOrderedBy" following "placed" and then "contains"
    When the client application calls it with the full name "Ada"
    Then it answers the products of every order Ada placed

  @id:scn~persistence.semantic-repository-query-runner-refuses-an-unknown-relationship-at-startup~1
  # Covers: req~query-the-semantic-graph-from-spring-data-repositories~1
  Scenario: Refuse a method with an unknown relationship at startup
    Given the repository of "Customer" declares a method following "bought"
    When the application starts
    Then the start fails with an error that names the method, "bought", and the relationships of "Customer"

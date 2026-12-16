@pending
Feature: graph-projector
  Every committed change of an aggregate must reach its vertex and its edges in the property graph, in the order of the commits, so that a graph query sees what a SQL query sees once the change is applied; a graph that fell behind or was lost must be rebuilt from the relational state.

  @id:scn~persistence.graph-projector-projects-a-committed-aggregate-into-the-graph~1
  # Covers: req~keep-the-graph-in-step-with-committed-aggregates~1
  Scenario: Project a committed aggregate into the graph
    Given the customer "c-1" placed the order "o-1"
    When the client application commits the change
    Then the graph has the vertex "Customer" "c-1" with an edge "PLACED" to the vertex "Order" "o-1"

  @id:scn~persistence.graph-projector-rebuilds-the-graph-from-the-relational-state~1
  # Covers: req~keep-the-graph-in-step-with-committed-aggregates~1
  Scenario: Rebuild the graph from the relational state
    Given the graph was dropped
    When the operator rebuilds the graph
    Then every aggregate and relationship of the relational state is a vertex or an edge again

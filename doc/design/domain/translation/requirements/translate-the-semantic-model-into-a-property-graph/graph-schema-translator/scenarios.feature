Feature: graph-schema-translator
  The semantic model must translate into a property graph on the database behind the gateway: a vertex label per aggregate and entity and an edge label per relationship between them, created through SQL so that the graph is reached through the gateway like any table, with statements that can run again without effect.

  @id:scn~translation.graph-schema-translator-translates-concepts-into-vertex-and-edge-labels~1
  # Covers: req~translate-the-semantic-model-into-a-property-graph~1
  # Needs: at
  Scenario: Translate aggregates into vertex labels and relationships into edge labels
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the aggregate "Order" with identity "orderId" and attribute "total" of type "DECIMAL"
    And the relationship "placed" from "Customer" to many "Order"
    When the semantic model is translated into the property graph "shop_graph"
    Then the graph "shop_graph" is created only when it does not exist
    And it has the vertex labels "Customer" and "Order" and the edge label "PLACED"

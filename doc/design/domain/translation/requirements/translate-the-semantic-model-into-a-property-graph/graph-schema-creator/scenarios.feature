@gateway
Feature: graph-schema-creator
  The library creates the property graph of the semantic model in Apache AGE, through the gateway or on the database
  itself; a database without AGE is refused with an error that says how to load it, before any statement of the graph.

  @id:scn~translation.graph-schema-creator-refuses-a-database-without-apache-age~1
  # Covers: req~translate-the-semantic-model-into-a-property-graph~1
  # Needs: at
  Scenario: Refuse to create the property graph on a database without Apache AGE
    Given a database without the extension "age"
    When the application creates the property graph of its semantic model there
    Then the creation fails with "E-SGR-SPR-32" naming "CREATE EXTENSION age" and "shared_preload_libraries"

  @id:scn~translation.graph-schema-creator-creates-the-graph-once~1
  # Covers: req~translate-the-semantic-model-into-a-property-graph~1
  # Needs: at
  Scenario: Create the property graph through the gateway twice and change nothing the second time
    Given the database behind the gateway with the extension "age"
    When the application creates the property graph of its semantic model there twice
    Then the graph has the vertex label of every aggregate of the model

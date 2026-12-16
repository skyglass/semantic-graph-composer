@pending
Feature: relationship-direction-translator
  A semantic query must follow a relationship by its inverse name, and a symmetric relationship in both directions, in SQL and in Cypher, from the one direction that is stored.

  @id:scn~translation.relationship-direction-translator-follow-a-relationship-by-its-inverse-name~1
  # Covers: req~follow-inverse-and-symmetric-relationships-in-queries~1
  Scenario: Follow a relationship by its inverse name
    Given "Customer" has the relationship "placed" to "Order" with the inverse "placedBy"
    When the client application queries "Order" following "placedBy"
    Then the SQL joins the foreign key of "placed"
    And the Cypher follows the edge "placed" against its direction

  @id:scn~translation.relationship-direction-translator-follow-a-symmetric-relationship-both-ways~1
  # Covers: req~follow-inverse-and-symmetric-relationships-in-queries~1
  Scenario: Follow a symmetric relationship both ways
    Given "Person" has the symmetric relationship "knows" to "Person"
    When the client application queries "Person" following "knows"
    Then the SQL reads the link table in both directions
    And the Cypher pattern of "knows" has no direction

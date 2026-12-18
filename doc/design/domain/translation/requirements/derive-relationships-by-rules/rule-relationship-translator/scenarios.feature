@pending
Feature: rule-relationship-translator
  A relationship of the model may be derived by a rule from other relationships, such as an aunt as a sibling of a parent; a semantic query follows it in SQL and in Cypher, computed when asked and never stored, and names the rule it follows.

  @id:scn~translation.rule-relationship-translator-follow-a-derived-relationship~1
  # Covers: req~derive-relationships-by-rules~1
  Scenario: Follow a relationship derived by a rule
    Given "Person" has the relationship "auntOf" derived as "hasParent" then "hasSibling"
    When the client application queries "Person" following "auntOf"
    Then the SQL joins the link tables of "hasParent" and "hasSibling"
    And the Cypher follows the path of "hasParent" and "hasSibling"
    And no table stores "auntOf"

  @id:scn~translation.rule-relationship-translator-refuse-a-rule-over-an-unknown-relationship~1
  # Covers: req~derive-relationships-by-rules~1
  Scenario: Refuse a rule over a relationship the model does not have
    Given "Person" has the relationship "auntOf" derived as "hasParent" then "hasCousin"
    When the build compiles the model
    Then the build fails naming "auntOf" and "hasCousin"

@pending
Feature: qualified-relationship-translator
  A relationship that carries attributes of its own, such as the start date of an employment, must be translated into a link table with those attributes as columns and a graph edge with them as properties, and published in the ontology as a concept of its own (the n-ary relation pattern).

  @id:scn~translation.qualified-relationship-translator-keep-a-relationships-own-attributes-in-the-table-and-on-the-edge~1
  # Covers: req~translate-relationships-that-carry-their-own-facts~1
  Scenario: Keep a relationship's own attributes in the table and on the edge
    Given "Company" has the relationship "employs" to "Person" with the attribute "startDate" of type date
    When the build translates the semantic model
    Then the link table of "employs" has the column "start_date"
    And the edge "employs" has the property "startDate"
    And the ontology has the concept "Employment" linking "Company" and "Person"

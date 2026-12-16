@pending
Feature: named-graph-translator
  The property graph must keep the schema, the instances of each quality level (raw, validated, published), and the provenance of every write in named graphs of their own, so that a consumer reads only published instances and provenance never mixes with the data it describes.

  @id:scn~translation.named-graph-translator-keep-an-invalid-instance-out-of-the-published-graph~1
  # Covers: req~separate-schema-instances-and-provenance-into-named-graphs~1
  Scenario: Keep an invalid instance out of the published graph
    Given the customer "c-1" violates the shape of "Customer"
    When the graph is projected
    Then "c-1" is in the raw graph and not in the published graph

  @id:scn~translation.named-graph-translator-keep-provenance-in-its-own-graph~1
  # Covers: req~separate-schema-instances-and-provenance-into-named-graphs~1
  Scenario: Keep provenance in its own graph
    Given the order "o-1" was placed by the client login "alice"
    When the graph is projected
    Then the provenance graph holds the activity that generated "o-1", associated with "alice"
    And the published graph holds "o-1" without provenance vertices

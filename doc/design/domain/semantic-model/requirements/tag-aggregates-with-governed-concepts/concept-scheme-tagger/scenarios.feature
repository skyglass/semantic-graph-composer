@pending
Feature: concept-scheme-tagger
  An aggregate must be tagged with concepts of a governed concept scheme, a SKOS taxonomy published with the ontology and stored as rows and vertices, instead of enums or subclasses, so that tags are curated and versioned, and a query by a broader concept finds everything tagged with a narrower one.

  @id:scn~semantic-model.concept-scheme-tagger-find-a-tagged-aggregate-by-a-broader-concept~1
  # Covers: req~tag-aggregates-with-governed-concepts~1
  Scenario: Find a tagged aggregate by a broader concept
    Given the concept scheme "Product Categories" in which "Electronics" is narrower than "Goods"
    And the product "p-1" is tagged "Electronics"
    When the client application queries the products tagged "Goods"
    Then the answer holds "p-1"

  @id:scn~semantic-model.concept-scheme-tagger-refuse-a-tag-outside-the-scheme~1
  # Covers: req~tag-aggregates-with-governed-concepts~1
  Scenario: Refuse a tag outside the scheme
    Given the concept scheme "Product Categories" without the concept "Weapons"
    When the client application tags the product "p-1" "Weapons"
    Then the tag is refused with an error that names the concept and the scheme

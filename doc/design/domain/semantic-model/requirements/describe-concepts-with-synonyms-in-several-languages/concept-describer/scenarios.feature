@pending
Feature: concept-describer
  Every concept, attribute, and relationship must carry a preferred label, synonyms, and a definition in one or more languages, published in the ontology as skos:prefLabel, skos:altLabel, and skos:definition with language tags, so that domain experts read the model in their own words.

  @id:scn~semantic-model.concept-describer-publish-a-concepts-labels-and-synonyms-in-two-languages~1
  # Covers: req~describe-concepts-with-synonyms-in-several-languages~1
  Scenario: Publish a concept's labels and synonyms in two languages
    Given the concept "Customer" with the preferred labels "Customer"@en and "Kunde"@de and the synonym "Client"@en
    When the build publishes the ontology
    Then "Customer" has the preferred label "Kunde"@de and the synonym "Client"@en

  @id:scn~semantic-model.concept-describer-refuse-two-preferred-labels-in-one-language~1
  # Covers: req~describe-concepts-with-synonyms-in-several-languages~1
  Scenario: Refuse two preferred labels in one language
    Given the concept "Customer" with the preferred labels "Customer"@en and "Buyer"@en
    When the build compiles the semantic model
    Then the build fails with an error that names "Customer" and the language "en"

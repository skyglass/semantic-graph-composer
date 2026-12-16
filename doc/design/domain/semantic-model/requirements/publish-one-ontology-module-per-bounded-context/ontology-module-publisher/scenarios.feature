@pending
Feature: ontology-module-publisher
  Each bounded context must publish an ontology module of its own, with its own IRI, importing only the modules and the standard vocabularies (Dublin Core terms, PROV-O, DCAT, SKOS) it reuses. A term that two contexts use with different meanings must be two concepts, each narrower than a shared concept by skos:broader, never subclasses of one enterprise-wide class.

  @id:scn~semantic-model.ontology-module-publisher-keep-a-term-with-two-meanings-in-two-modules~1
  # Covers: req~publish-one-ontology-module-per-bounded-context~1
  Scenario: Keep a term with two meanings in two modules
    Given the bounded contexts "Ingestion" and "Playback" each define the concept "Video"
    When the build publishes the ontology
    Then each context's module has its own class "Video"
    And both classes are narrower than the shared concept "Video" by skos:broader, not by rdfs:subClassOf

  @id:scn~semantic-model.ontology-module-publisher-import-a-reused-standard-vocabulary~1
  # Covers: req~publish-one-ontology-module-per-bounded-context~1
  Scenario: Import a reused standard vocabulary
    Given the concept "Team" of the context "Catalog" is a kind of "prov:Agent"
    When the build publishes the ontology
    Then the module of "Catalog" imports PROV-O and "Team" is a subclass of "prov:Agent"

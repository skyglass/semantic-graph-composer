Feature: semantic-model-generator
  The build must generate the annotated base classes of every concept from the concept tables of the bounded context's domain model, so that the specification is the one source of the model's shape and the developer writes only the behaviour in subclasses that the generator never overwrites.

  @id:scn~semantic-model.semantic-model-generator-generates-annotated-base-classes-from-the-concept-tables~1
  # Covers: req~generate-the-semantic-model-from-the-specification~1
  # Needs: at
  Scenario: Generate annotated base classes from the concept tables
    Given the domain model of the context "sales" lists the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    When the developer builds the application
    Then the class "CustomerBase" is generated with "@Aggregate", "@Identity" on "customerId", and "@Attribute" on "fullName"
    And the developer's class "Customer" is not generated

  @id:scn~semantic-model.semantic-model-generator-refuses-a-concept-table-row-without-identity~1
  # Covers: req~generate-the-semantic-model-from-the-specification~1
  # Needs: at
  Scenario: Refuse a concept table row of an aggregate without identity
    Given the domain model of the context "sales" lists the aggregate "Customer" without identity
    When the developer builds the application
    Then the build fails with "E-SGR-GEN-2" naming the row of "Customer" in the domain model

  @id:scn~semantic-model.semantic-model-generator-refuses-a-relationship-to-an-unknown-concept~1
  # Covers: req~generate-the-semantic-model-from-the-specification~1
  # Needs: at
  Scenario: Refuse a relationship to a concept the domain model lacks
    Given the domain model of the context "sales" lists the aggregate "Customer" with the relationship "fills" to "Basket"
    When the developer builds the application
    Then the build fails with "E-SGR-GEN-5" naming "Basket" in the domain model

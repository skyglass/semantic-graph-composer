Feature: semantic-model-compiler
  A developer must be able to describe the concepts of a subject area with the annotations of the semantic graph composer on domain-driven design classes (aggregate, entity, value object, concept, identity, attribute, relationship, domain event, rule) and get its semantic model from the build; a description that cannot be stored or translated must fail the build with an error that names the class, the member, and what to change.

  @id:scn~semantic-model.semantic-model-compiler-compiles-annotated-aggregates-into-a-semantic-model~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Compile annotated aggregates and their relationship into a semantic model
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "fullName" of type "TEXT"
    And the class "Order" is annotated as aggregate with identity "orderId" and attribute "total" of type "DECIMAL"
    And "Customer" has the relationship "placed" to many "Order" with the inverse "placedBy"
    When the developer builds the application
    Then the semantic model describes the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And it describes the relationship "placed" from "Customer" to many "Order" with the inverse "placedBy"

  @id:scn~semantic-model.semantic-model-compiler-refuses-an-aggregate-without-identity~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Refuse an aggregate without identity
    Given the class "Customer" is annotated as aggregate without identity and with attribute "fullName" of type "TEXT"
    When the developer builds the application
    Then the build fails with "E-SGR-MOD-2" naming "Customer" and asking for "@Identity"

  @id:scn~semantic-model.semantic-model-compiler-refuses-a-relationship-to-a-class-that-is-no-concept~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Refuse a relationship to a class that is no concept
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "fullName" of type "TEXT"
    And "Customer" has the relationship "prefers" to the class "Brand", which is not annotated
    When the developer builds the application
    Then the build fails with "E-SGR-PROC-3" naming "Customer.prefers" and asking for "@Aggregate"

  @id:scn~semantic-model.semantic-model-compiler-refuses-an-append-only-aggregate-with-a-version~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Refuse an append-only aggregate with a version
    Given the class "Receipt" is annotated as append-only aggregate with identity "receiptId" and a version
    When the developer builds the application
    Then the build fails with "E-SGR-PROC-14" naming "Receipt" and asking for "@AggregateVersion"

  @id:scn~semantic-model.semantic-model-compiler-refuses-an-enumeration-with-a-value-twice~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Refuse an enumeration that lists a value twice
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "tier" of type "TEXT" with the values "basic", "premium", and "basic"
    When the developer builds the application
    Then the build fails with "E-SGR-PROC-15" naming "Customer.tier" and "basic"

  @id:scn~semantic-model.semantic-model-compiler-refuses-an-enumeration-value-that-does-not-fit-its-datatype~1
  # Covers: req~describe-the-domain-with-semantic-annotations~1
  # Needs: at
  Scenario: Refuse an enumeration value that does not fit its datatype
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "level" of type "INTEGER" with the values "1", "2", and "gold"
    When the developer builds the application
    Then the build fails with "E-SGR-PROC-15" naming "Customer.level" and "gold"

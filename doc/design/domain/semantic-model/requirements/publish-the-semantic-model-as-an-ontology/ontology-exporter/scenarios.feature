Feature: ontology-exporter
  The build must publish the semantic model as an OWL ontology in Turtle beside the application, so that domain experts and ontology tools read the same blueprint the application is built from: concepts as classes with their labels, definitions, and broader concepts, attributes as datatype properties, and relationships as object properties with their inverse, transitivity, and symmetry.

  @id:scn~semantic-model.ontology-exporter-publishes-concepts-attributes-and-relationships~1
  # Covers: req~publish-the-semantic-model-as-an-ontology~1
  # Needs: at
  Scenario: Publish concepts, attributes, and relationships as an OWL ontology
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "fullName" of type "TEXT"
    And the class "Order" is annotated as aggregate with identity "orderId" and attribute "total" of type "DECIMAL"
    And "Customer" has the relationship "placed" to many "Order" with the inverse "placedBy"
    When the developer builds the application
    Then the ontology declares the class "Customer" and the class "Order"
    And it declares the datatype property "Customer.fullName" with the range "xsd:string"
    And it declares the object property "Customer.placed" from "Customer" to "Order" with the inverse "Order.placedBy"

  @id:scn~semantic-model.ontology-exporter-publishes-the-taxonomy-of-concepts~1
  # Covers: req~publish-the-semantic-model-as-an-ontology~1
  # Needs: at
  Scenario: Publish the taxonomy of concepts
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "fullName" of type "TEXT"
    And the class "PremiumCustomer" is annotated as a concept narrower than "Customer" with the definition "A customer with a yearly contract"
    When the developer builds the application
    Then the ontology declares "PremiumCustomer" as a subclass of "Customer" with the definition "A customer with a yearly contract"

  @id:scn~semantic-model.ontology-exporter-publishes-a-transitive-relationship~1
  # Covers: req~publish-the-semantic-model-as-an-ontology~1
  # Needs: at
  Scenario: Publish a transitive relationship
    Given the class "Category" is annotated as aggregate with identity "categoryId" and attribute "title" of type "TEXT"
    And "Category" has the transitive relationship "partOf" to one "Category"
    When the developer builds the application
    Then the ontology declares "Category.partOf" as a transitive object property

  @id:scn~semantic-model.ontology-exporter-publishes-the-values-of-an-enumeration~1
  # Covers: req~publish-the-semantic-model-as-an-ontology~1
  # Needs: at
  Scenario: Publish the values of an enumeration as the range of its attribute
    Given the class "Customer" is annotated as aggregate with identity "customerId" and attribute "tier" of type "TEXT" with the values "basic" and "premium"
    When the developer builds the application
    Then it declares the datatype property "Customer.tier" with a range of one of "basic" and "premium"

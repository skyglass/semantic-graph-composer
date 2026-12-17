Feature: aggregate-repository
  A client application must save, find, and delete its annotated aggregates through SQL Gateway Composer without an ORM, with statements the SQL module of its database generates from the semantic model: its attributes, its references, and the link tables of its relationships to many. A save of an aggregate with synchronous writes changes it only at the version the application loaded and refuses it when another instance changed it since; a transaction that saves an aggregate with asynchronous writes and one without is refused before a statement is sent. A read after a synchronous save sees the saved aggregate, and after an asynchronous one once the gateway applied it.

  @gateway
  @id:scn~persistence.aggregate-repository-saves-and-finds-an-aggregate~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Save and find an aggregate with its relationships
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    When the application saves the customer "c-1" named "Ada" who knows "c-2" and "c-3"
    Then finding "c-1" in the same session gives "Ada" who knows "c-2" and "c-3", at version 1

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-saving-an-aggregate-another-instance-changed~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse saving an aggregate that another instance changed
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the application saved the customer "c-1" named "Ada", and another instance renamed it "Ada Lovelace"
    When the application saves its copy of "c-1" named "Ada King"
    Then the save fails with "E-SGR-SPR-2" naming "Customer" and "c-1"
    And "c-1" is still named "Ada Lovelace", at version 2

  @gateway
  @id:scn~persistence.aggregate-repository-deletes-an-aggregate~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Delete an aggregate with its relationships
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the application saved the customer "c-1" named "Ada" who knows "c-2"
    When the application deletes "c-1"
    Then "c-1" is not found, and no relationship of "c-1" is left

  @gateway
  @id:scn~persistence.aggregate-repository-refuses-mixing-write-modes-in-one-transaction~1
  # Covers: req~persist-aggregates-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a transaction that saves an asynchronous and a synchronous aggregate
    Given the aggregate "Customer" with identity "customerId", attribute "fullName" of type "TEXT", and the relationship "knows" to many "Customer"
    And the aggregate "Payment" with asynchronous writes, identity "paymentId", and attribute "amount" of type "DECIMAL"
    When the application saves the payment "p-1" and then the customer "c-1" in one transaction
    Then the save of "c-1" fails with "E-SGR-SPR-3" naming "Payment" and "Customer"
    And neither "p-1" nor "c-1" is stored

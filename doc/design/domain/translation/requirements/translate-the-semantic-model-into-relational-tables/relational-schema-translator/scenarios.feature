Feature: relational-schema-translator
  The semantic model must translate into the DDL of a relational schema in the dialect of the database behind the gateway: a table per aggregate and entity keyed by its identity, a column per attribute, a reference column or a link table per relationship, and a JSON column per value object, with references between aggregates by identity only and statements that can run again without effect.

  @id:scn~translation.relational-schema-translator-translates-an-aggregate-into-a-table~1
  # Covers: req~translate-the-semantic-model-into-relational-tables~1
  # Needs: at
  Scenario: Translate an aggregate into a table keyed by its identity
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    When the semantic model is translated into relational tables
    Then the table "customer" has the primary key "customer_id" of type "TEXT" and the column "full_name" of type "TEXT"

  @id:scn~translation.relational-schema-translator-translates-a-relationship-to-many-into-a-link-table~1
  # Covers: req~translate-the-semantic-model-into-relational-tables~1
  # Needs: at
  Scenario: Translate a relationship to many into a link table
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the aggregate "Order" with identity "orderId" and attribute "total" of type "DECIMAL"
    And the relationship "placed" from "Customer" to many "Order"
    When the semantic model is translated into relational tables
    Then the link table "customer_placed" has the columns "source_id" and "target_id" as its primary key
    And no table has a foreign key

  @id:scn~translation.relational-schema-translator-keeps-a-value-object-in-a-json-column~1
  # Covers: req~translate-the-semantic-model-into-relational-tables~1
  # Needs: at
  Scenario: Keep a value object in a JSON column of its owner
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the value object "Address" with attribute "city" of type "TEXT"
    And the relationship "livesAt" from "Customer" to one "Address"
    When the semantic model is translated into relational tables
    Then the table "customer" has the column "lives_at" of type "JSONB"
    And no table is created for "address"

  @id:scn~translation.relational-schema-translator-checks-the-values-of-an-enumeration~1
  # Covers: req~translate-the-semantic-model-into-relational-tables~1
  # Needs: at
  Scenario: Check the values of an enumeration in its column
    Given the aggregate "Customer" with identity "customerId" and attribute "tier" of type "TEXT" with the values "basic" and "premium"
    When the semantic model is translated into relational tables
    Then the table "customer" has the check "customer_tier_values" that allows only "basic" and "premium" in "tier"

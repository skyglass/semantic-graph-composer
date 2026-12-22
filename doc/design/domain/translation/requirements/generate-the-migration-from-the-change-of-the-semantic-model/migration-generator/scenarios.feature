# Proven by the build (semantic-graph-maven-plugin) and through the gateway (semantic-graph-gateway-it), not by the
# translator's suite.
@migration
Feature: migration-generator
  The build must compare the compiled semantic model with the model of the application's last earlier release and write a Flyway migration with only the difference, which the application applies through its data source, so through the gateway. A change is safe in steps, like a deprecation in a programming language: an addition is compatible; an element to be removed or replaced is first deprecated (Java's `@Deprecated(since = ..., forRemoval = true)`), which keeps its column, marks it `owl:deprecated`, and warns every client that still uses it at compile time; only a later release removes it, as a new major model version. The build refuses a removal, rename, or type change of an element the released model has not deprecated, and an addition the stored rows cannot satisfy, each with an error code that names the element and what to do instead; it refuses a released migration that changed, and a migration of the release in development that a deployment already applied, recorded by the deployment beside the released models. The client must fix every use of a deprecated element before the release that removes it, and the build fails a release that removes an element the deployed release still used, naming the client code to fix.

  @id:scn~translation.migration-generator-write-only-the-difference-as-the-next-migration~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Write only the difference as the next migration
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model adds the attribute "email" to "Customer"
    When the build releases the compiled semantic model as release "2"
    Then the migration "V2__semantic_graph_1_1.sql" is written
    And it adds the column "email" to the table "customer" and nothing else
    And the change is classified compatible as version "1.1"

  @id:scn~translation.migration-generator-deprecate-an-element-before-removing-it~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Deprecate an element before removing it
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model adds "fullName" and deprecates "name" for removal since "2", replaced by "fullName"
    When the build releases the compiled semantic model as release "2"
    Then the migration "V2__semantic_graph_1_1.sql" adds the column "full_name", keeps the column "name", and copies its values
    And the ontology marks "Customer.name" owl:deprecated
    And a client that still uses "name" compiles with a deprecation warning

  @id:scn~translation.migration-generator-remove-a-deprecated-element-in-a-breaking-version~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Remove a deprecated element in a breaking version
    Given release "2" released the semantic model version "1.1" in which "Customer.name" is deprecated for removal
    And the compiled semantic model removes "name"
    When the build releases the compiled semantic model as release "3"
    Then the migration "V2__semantic_graph_2_0.sql" drops the column "name"
    And the change is classified breaking as version "2.0"

  @id:scn~translation.migration-generator-refuse-removing-an-element-that-was-not-deprecated~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse removing an element that was not deprecated
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model removes "name"
    When the build releases the compiled semantic model as release "2"
    Then the build fails with "E-SGR-MIG-1" naming "Customer.name" and asking to deprecate it first
    And no migration is written

  @id:scn~translation.migration-generator-refuse-a-required-attribute-the-stored-rows-lack~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse a required attribute the stored rows lack
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model adds the required attribute "email" to "Customer"
    When the build releases the compiled semantic model as release "2"
    Then the build fails with "E-SGR-MIG-4" naming "Customer.email" and asking to add it as optional
    And no migration is written

  @id:scn~translation.migration-generator-refuse-a-released-migration-that-changed~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse a released migration that changed
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And somebody edited line 3 of the released migration "V1__semantic_graph_1_0.sql"
    When the build releases the compiled semantic model as release "2"
    Then the build fails with "E-SGR-MIG-6" naming "V1__semantic_graph_1_0.sql" at "line 3"


  @id:scn~translation.migration-generator-refuse-to-rewrite-a-migration-a-deployment-applied~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse to rewrite a migration a deployment applied
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And a deployment applied "V1__semantic_graph_1_0.sql" as it is
    And the compiled semantic model adds the attribute "email" to "Customer"
    When the build releases the compiled semantic model as release "1"
    Then the build fails with "E-SGR-MIG-10" naming "V1__semantic_graph_1_0.sql" and asking for the next release or a reset of the deployment
    And the migration "V1__semantic_graph_1_0.sql" is unchanged

  @id:scn~translation.migration-generator-rewrite-a-migration-no-deployment-applied~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Rewrite a migration no deployment applied
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model adds the attribute "email" to "Customer"
    When the build releases the compiled semantic model as release "1"
    Then the migration "V1__semantic_graph_1_0.sql" is written
    And it creates the column "email"

  @id:scn~translation.migration-generator-write-the-change-as-the-next-release-after-a-deployment~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Write the change as the next release after a deployment applied the current one
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And a deployment applied "V1__semantic_graph_1_0.sql" as it is
    And the compiled semantic model adds the attribute "email" to "Customer"
    When the build releases the compiled semantic model as release "2"
    Then the migration "V2__semantic_graph_1_1.sql" is written
    And it adds the column "email" to the table "customer" and nothing else

  @id:scn~translation.migration-generator-refuse-a-damaged-record-of-applied-migrations~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse a damaged record of applied migrations
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the record of the migrations a deployment applied is damaged
    When the build releases the compiled semantic model as release "1"
    Then the build fails with "E-SGR-MIG-11" naming "applied-1.json" and asking to restore it

  @gateway
  @id:scn~translation.migration-generator-keep-the-data-through-every-migration-through-the-gateway~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Keep the data through every migration through the gateway
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And release "2" released the semantic model version "1.1" that adds "fullName" and deprecates "name", replaced by "fullName"
    And the application wrote the customer "c-1" named "Ada" at version "1.0" through the gateway
    When the application starts with version "1.1" through the gateway
    Then the customer "c-1" has the name "Ada" and the full name "Ada"
    And every migration replayed from an empty schema and from every earlier version gives the schema of version "1.1" and keeps the rows

  @id:scn~translation.migration-generator-fail-the-build-while-the-deployed-version-still-uses-a-deprecated-element~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Fail the build while the deployed release still uses a deprecated element
    Given release "2" deprecated "Customer.name" for removal and its class "com.example.Report" still reads it
    And the compiled semantic model removes "name"
    When the build releases the compiled semantic model as release "3"
    Then the build fails with "E-SGR-MIG-7" naming "Customer.name", release "2", and "com.example.Report.owner"
    And no migration is written for release "3"

  @id:scn~translation.migration-generator-remove-an-element-once-no-release-uses-it~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Remove an element once no release uses it
    Given release "2" deprecated "Customer.name" for removal and its class "com.example.Report" still reads it
    And release "3" no longer reads it
    And the compiled semantic model removes "name"
    When the build releases the compiled semantic model as release "4"
    Then the migration "V2__semantic_graph_2_0.sql" drops the column "name"

  @id:scn~translation.migration-generator-refuse-replacing-an-attribute-of-an-append-only-aggregate-with-copied-values~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse replacing an attribute of an append-only aggregate with copied values
    Given release "1" released the semantic model version "1.0" in which the append-only "Receipt" has the attribute "amount"
    And the compiled semantic model adds "total" to "Receipt" and deprecates "amount" for removal since "2", replaced by "total"
    When the build releases the compiled semantic model as release "2"
    Then the build fails with "E-SGR-MIG-8" naming "Receipt.amount" and asking to keep the stored rows as they are
    And no migration is written

  @id:scn~translation.migration-generator-count-the-stored-rows-as-saved-once-when-the-version-is-added~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Count the stored rows as saved once when an aggregate gets its version
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "name"
    And the compiled semantic model gives "Customer" the aggregate version "version"
    When the build releases the compiled semantic model as release "2"
    Then the change is classified compatible as version "1.1"
    And it adds the column "version" to the table "customer" with every stored row at version 1

  @id:scn~translation.migration-generator-adds-a-value-to-an-enumeration~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Add a value to an enumeration as a compatible change
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "tier" with the values "basic" and "premium"
    And the compiled semantic model adds the value "gold" to "Customer.tier"
    When the build releases the compiled semantic model as release "2"
    Then the change is classified compatible as version "1.1"
    And the migration "V2__semantic_graph_1_1.sql" replaces the check "customer_tier_values" with one that allows "basic", "premium", and "gold"

  @id:scn~translation.migration-generator-refuses-removing-a-value-that-was-not-deprecated~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Refuse removing a value of an enumeration that was not deprecated
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "tier" with the values "basic", "premium", and "gold"
    And the compiled semantic model removes the value "gold" from "Customer.tier"
    When the build releases the compiled semantic model as release "2"
    Then the build fails with "E-SGR-MIG-9" naming "Customer.tier" and asking to deprecate "gold" first
    And no migration is written

  @id:scn~translation.migration-generator-removes-a-deprecated-value~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  # Needs: at
  Scenario: Remove a value of an enumeration deprecated in an earlier release
    Given release "1" released the semantic model version "1.0" in which "Customer" has the attribute "tier" with the values "basic", "premium", and "gold"
    And release "2" deprecated the value "gold" of "Customer.tier"
    And the compiled semantic model removes the value "gold" from "Customer.tier"
    When the build releases the compiled semantic model as release "3"
    Then the change is classified breaking as version "2.0"
    And the migration "V2__semantic_graph_2_0.sql" replaces the check "customer_tier_values" with one that allows "basic" and "premium"

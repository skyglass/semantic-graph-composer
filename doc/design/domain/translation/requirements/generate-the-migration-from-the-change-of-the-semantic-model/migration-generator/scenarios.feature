@pending
Feature: migration-generator
  The build must compare the compiled semantic model with the deployed one and write a Flyway migration with only the difference. A change is safe in steps, like a deprecation in a programming language: an addition is compatible; an element to be removed or replaced is first deprecated (Java's `@Deprecated(since = ..., forRemoval = true)`), which keeps its column and warns every client that still uses it at compile time; only a later breaking version removes it. The client must fix every use of a deprecated element before the version that removes it: the build records in the deployed model which deprecated elements the client still uses, and fails a version that removes an element the deployed version still used, as it fails a removal, rename, or type change of an element that the deployed model has not deprecated.

  @id:scn~translation.migration-generator-write-only-the-difference-as-the-next-migration~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  Scenario: Write only the difference as the next migration
    Given the deployed semantic model version 3 in which "Customer" has the attribute "name"
    And the compiled semantic model adds the attribute "email" to "Customer"
    When the build generates the migration
    Then the next migration adds the column "email" to the table of "Customer"
    And the change is classified compatible

  @id:scn~translation.migration-generator-deprecate-an-element-before-removing-it~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  Scenario: Deprecate an element before removing it
    Given the deployed semantic model version 3 in which "Customer" has the attribute "name"
    And the compiled semantic model adds "fullName" and deprecates "name" for removal since version 4
    When the build generates the migration
    Then the next migration adds the column "full_name" and keeps the column "name"
    And the ontology marks "Customer.name" owl:deprecated
    And a client that still uses "name" compiles with a deprecation warning

  @id:scn~translation.migration-generator-remove-a-deprecated-element-in-a-breaking-version~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  Scenario: Remove a deprecated element in a breaking version
    Given the deployed semantic model version 4 in which "Customer.name" is deprecated for removal and no longer used by the client
    And the compiled semantic model version 5 removes "name"
    When the build generates the migration
    Then the next migration drops the column "name"
    And the change is classified breaking

  @id:scn~translation.migration-generator-refuse-removing-an-element-that-was-not-deprecated~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  Scenario: Refuse removing an element that was not deprecated
    Given the deployed semantic model in which "Customer" has the attribute "name" without a deprecation
    And the compiled semantic model removes or renames "name"
    When the build generates the migration
    Then the build fails with an error that names "Customer.name" and asks to deprecate it in a version first

  @id:scn~translation.migration-generator-fail-the-build-while-the-deployed-version-still-uses-a-deprecated-element~1
  # Covers: req~generate-the-migration-from-the-change-of-the-semantic-model~1
  Scenario: Fail the build while the deployed version still uses a deprecated element
    Given the deployed semantic model version 4 in which "Customer.name" is deprecated and still used by the client
    And the compiled semantic model version 5 removes "name"
    When the build generates the migration
    Then the build fails with an error that names "Customer.name" and the client code to fix in version 4 first

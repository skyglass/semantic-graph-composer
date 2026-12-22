Feature: relational-schema-migrator
  A client application must get the relational schema of its semantic model as a Flyway migration that the build generates with the SQL module of its database, never with an ORM, and that the application applies through its data source, so through SQL Gateway Composer: on an empty schema the migration creates every table, and on a schema that has it, applying it again changes nothing. The generated migrations keep a history table of their own and run after the application's own migrations. A native analytical query of the application must name only tables and columns of the semantic model and bind every value as a parameter: the build refuses any other query, naming the query, its line, and the table, column, or value, and the application runs the checked query through the gateway. The migration also creates the version guard of every aggregate with asynchronous writes and a version, so the application's start only checks that the guard is there and needs no right to create functions or triggers.

  @gateway
  @id:scn~persistence.relational-schema-migrator-applies-the-generated-migration-on-an-empty-schema~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Apply the generated migration on an empty schema
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the build wrote the migration of the semantic model
    When the application starts through the gateway on an empty schema
    Then the table "customer" has the columns "customer_id" and "full_name"
    And the history table "semantic_graph_schema_history" records the version "1"

  @gateway
  @id:scn~persistence.relational-schema-migrator-changes-nothing-on-a-schema-that-has-the-migration~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Change nothing on a schema that has the migration
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the build wrote the migration of the semantic model
    And the application started through the gateway and wrote the customer "c-1" named "Ada"
    When the application starts through the gateway again
    Then no migration is applied
    And the customer "c-1" is still named "Ada"

  @gateway
  @id:scn~persistence.relational-schema-migrator-runs-a-native-query-with-bound-parameters~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Run a native analytical query with bound parameters
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the build wrote the migration of the semantic model
    And the application started through the gateway and wrote the customer "c-1" named "Ada"
    And the native query "customers-named" is "SELECT customer_id FROM customer WHERE full_name = :name"
    When the application runs the native query "customers-named" with "name" set to "Ada"
    Then the query answers the customer "c-1"

  @id:scn~persistence.relational-schema-migrator-refuses-a-native-query-with-a-column-the-model-lacks~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a native query that names a column the semantic model lacks
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the native query "customers-nicknamed" is "SELECT customer_id FROM customer WHERE nickname = :nickname"
    When the build checks the native queries
    Then the build fails with "E-SGR-SQL-4" naming "customers-nicknamed" and "nickname"

  @id:scn~persistence.relational-schema-migrator-refuses-a-value-written-into-a-native-query~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a value written into a native query
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the native query "customers-named" is "SELECT customer_id FROM customer WHERE full_name = 'Ada'"
    When the build checks the native queries
    Then the build fails with "E-SGR-SQL-5" naming "customers-named" and "'Ada'"

  @gateway
  @id:scn~persistence.relational-schema-migrator-grants-a-separate-application-login-only-inserts-and-reads-of-an-append-only-aggregate~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Grant a separate application login only inserts and reads of an append-only aggregate
    Given the append-only aggregate "Receipt" with identity "receiptId" and attribute "amount" of type "DECIMAL"
    And the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the build wrote the migration of the semantic model
    When the migration login applies it through the gateway for the application login "app"
    Then "app" may insert and read "receipt", but not update or delete it
    And "app" may insert, read, update, and delete "customer"

  @gateway
  @id:scn~persistence.relational-schema-migrator-creates-the-version-guard-in-the-migration~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Create the version guard in the generated migration
    Given the aggregate "Wallet" with identity "walletId", attribute "balance" of type "DECIMAL", a version, and asynchronous writes
    And the build wrote the migration of the semantic model
    When the application starts through the gateway on an empty schema
    Then the table "wallet" has its version guard and its insert guard
    And a write of the wallet "w-1" at version 3 over version 1 is refused with "E-SGR-SQL-6"

  @gateway
  @id:scn~persistence.relational-schema-migrator-starts-the-repositories-without-creating-the-guard~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Start the repositories of a separate application login that may not create the guard
    Given the aggregate "Wallet" with identity "walletId", attribute "balance" of type "DECIMAL", a version, and asynchronous writes
    And the build wrote the migration of the semantic model
    And the migration login applied it through the gateway, and the application login "app" may only read and write the rows
    When the repositories of the application login "app" start
    Then they start, and the guard is the migration's

  @gateway
  @id:scn~persistence.relational-schema-migrator-refuses-to-start-without-the-version-guard~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Refuse to start the repositories on a table without its version guard
    Given the aggregate "Wallet" with identity "walletId", attribute "balance" of type "DECIMAL", a version, and asynchronous writes
    And the build wrote the migration of the semantic model at schema generation 3
    And the application started through the gateway
    When the repositories start
    Then the start fails with "E-SGR-SPR-24" naming "wallet" and the migration to run

  @gateway
  @id:scn~persistence.relational-schema-migrator-migrates-a-schema-guarded-at-runtime~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Migrate a schema whose guard the repositories created when they started
    Given the aggregate "Wallet" with identity "walletId", attribute "balance" of type "DECIMAL", a version, and asynchronous writes
    And the build wrote the migration of the semantic model at schema generation 3
    And the application started through the gateway, and its repositories of schema generation 3 guarded the table
    And the build wrote the next migration of the unchanged model
    When the application starts through the gateway again
    Then the migration "2" is applied
    And the table "wallet" has its version guard and its insert guard
    And a write of the wallet "w-1" at version 3 over version 1 is refused with "E-SGR-SQL-6"

  @gateway
  @id:scn~persistence.relational-schema-migrator-keeps-the-guard-when-an-earlier-release-starts~1
  # Covers: req~apply-the-relational-schema-through-the-gateway~1
  # Needs: at
  Scenario: Keep the migration's guard when the repositories of an earlier release start
    Given the aggregate "Wallet" with identity "walletId", attribute "balance" of type "DECIMAL", a version, and asynchronous writes
    And the build wrote the migration of the semantic model
    And the application started through the gateway
    When the repositories of schema generation 3 start
    Then the guard is the migration's
    And a write of the wallet "w-1" at version 3 over version 1 is refused with "E-SGR-SQL-6"

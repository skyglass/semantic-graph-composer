Feature: database-plugin-chooser
  The library finds the plugins that generate the SQL of a database on the application's class path and chooses one: the plugin of the configured database (semantic-graph.database), else the only plugin there, else the plugin of the database the connection reports. It refuses to start when no plugin or two plugins generate the chosen database's SQL, when a plugin implements another version of the plugin interface than the library's, and when the migrations were generated for another database.

  @id:scn~persistence.database-plugin-chooser-chooses-the-only-plugin-on-the-class-path~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Choose the only plugin on the class path
    Given the class path has the library's own plugins
    When the application starts without the setting "semantic-graph.database"
    Then its statements and migrations come from the plugin of "PostgreSQL"

  @id:scn~persistence.database-plugin-chooser-chooses-the-plugin-of-the-configured-database~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Choose the plugin of the configured database
    Given the class path has the plugins of "PostgreSQL" and "Example"
    When the application starts with the setting "semantic-graph.database" set to "Example"
    Then its statements and migrations come from the plugin of "Example"

  @id:scn~persistence.database-plugin-chooser-chooses-the-plugin-of-the-database-the-connection-reports~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Choose the plugin of the database the connection reports
    Given the class path has the plugins of "PostgreSQL" and "Example"
    And the data source reaches a database that reports itself as "Example"
    When the application starts without the setting "semantic-graph.database"
    Then its statements and migrations come from the plugin of "Example"

  @id:scn~persistence.database-plugin-chooser-refuses-a-database-no-plugin-generates~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Refuse a database whose SQL no plugin generates
    Given the class path has the plugins of "PostgreSQL"
    When the application starts with the setting "semantic-graph.database" set to "Example"
    Then the start fails with "E-SGR-SQL-11" naming "Example" and "PostgreSQL"

  @id:scn~persistence.database-plugin-chooser-refuses-two-plugins-for-one-database~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Refuse two plugins for one database
    Given the class path has the plugins of "PostgreSQL" and "PostgreSQL"
    When the application starts without the setting "semantic-graph.database"
    Then the start fails with "E-SGR-SQL-12" naming "PostgreSQL"

  @id:scn~persistence.database-plugin-chooser-refuses-a-plugin-of-another-interface-version~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Refuse a plugin built against another version of the plugin interface
    Given the class path has the plugins of "PostgreSQL" and "Example", the plugin of "Example" built against version 0
    When the application starts with the setting "semantic-graph.database" set to "Example"
    Then the start fails with "E-SGR-SQL-10" naming "Example", "0", and "1"

  @id:scn~persistence.database-plugin-chooser-refuses-a-database-other-than-the-migrations-were-generated-for~1
  # Covers: req~choose-the-sql-generation-of-the-database~1
  # Needs: at
  Scenario: Refuse a database other than the one the migrations were generated for
    Given the class path has the plugins of "PostgreSQL" and "Example"
    And the migrations were generated for "PostgreSQL"
    When the application starts with the setting "semantic-graph.database" set to "Example"
    Then the start fails with "E-SGR-SPR-31" naming "PostgreSQL" and "Example"

Feature: spring-boot-configurer
  A Spring Boot application must get the semantic graph composer by adding its dependency: the semantic model its build compiled, the translator of its queries, a template that runs them through its data source, and the Hibernate settings for SQL Gateway Composer, each of which gives way to a bean the application defines.

  @id:scn~persistence.spring-boot-configurer-configures-the-semantic-graph-from-the-compiled-model~1
  # Covers: req~configure-the-semantic-graph-in-a-spring-boot-application~1
  # Needs: at
  Scenario: Configure the semantic graph from the compiled semantic model
    Given a Spring Boot application whose build compiled the semantic model of the aggregate "Customer" with identity "customerId" and asynchronous writes
    And its data source URL "jdbc:sgc://gateway.example:8765/shop"
    When the application starts
    Then it translates a query from "Customer" into SQL and into Cypher
    And Hibernate uses the dialect "org.hibernate.dialect.PostgreSQLDialect" and marks the writes of "customer" as asynchronous

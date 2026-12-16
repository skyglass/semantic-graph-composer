Feature: gateway-persistence-configurer
  A client application must persist its annotated aggregates with Hibernate through SQL Gateway Composer: with an sgc-jdbc URL, Hibernate must speak the dialect of the database behind the gateway without further settings, and every write of an aggregate annotated with asynchronous writes must reach the gateway as an asynchronous write, while the writes of other aggregates stay synchronous; a setting the application gives itself always wins.

  @id:scn~persistence.gateway-persistence-configurer-chooses-the-postgresql-dialect-for-an-sgc-jdbc-url~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Choose the PostgreSQL dialect for an sgc-jdbc URL
    Given the data source URL "jdbc:sgc://gateway.example:8765/shop"
    When Hibernate is configured for the semantic graph
    Then Hibernate uses the dialect "org.hibernate.dialect.PostgreSQLDialect"

  @id:scn~persistence.gateway-persistence-configurer-marks-the-writes-of-an-aggregate-with-asynchronous-writes~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Mark the writes of an aggregate with asynchronous writes
    Given the aggregate "Order" with identity "orderId" has asynchronous writes
    And the data source URL "jdbc:sgc://gateway.example:8765/shop"
    When Hibernate is configured for the semantic graph
    Then the statement 'insert into "order" (total, order_id) values (?, ?)' is sent as '/* sgc: async */ insert into "order" (total, order_id) values (?, ?)'

  @id:scn~persistence.gateway-persistence-configurer-leaves-the-writes-of-other-aggregates-synchronous~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Leave the writes of other aggregates synchronous
    Given the aggregate "Order" with identity "orderId" has asynchronous writes
    And the aggregate "Customer" with identity "customerId" has synchronous writes
    When Hibernate is configured for the semantic graph
    Then the statement 'update customer set full_name=? where customer_id=?' is sent unchanged
    And the statement 'select o.order_id from "order" o' is sent unchanged

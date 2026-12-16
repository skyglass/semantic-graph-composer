Feature: gateway-persistence-configurer
  A client application must persist its annotated aggregates with Hibernate through SQL Gateway Composer: with an sgc-jdbc URL, Hibernate must speak the dialect of the database behind the gateway without further settings, and every write of an aggregate annotated with asynchronous writes must reach the gateway as an asynchronous write, while the writes of other aggregates stay synchronous; a setting the application gives itself always wins. Hibernate must accept the gateway's answer to an asynchronous write, which has no row count, and still check the row count of every other write; it must refuse at startup an aggregate with asynchronous writes and a version attribute, and refuse a transaction that writes an aggregate with asynchronous writes and one without, before the conflicting statement is sent. Until SQL Gateway Composer reads write markers on the WebSocket protocol of `sgc-jdbc`, the application must be warned when its aggregates with asynchronous writes are behind an `sgc-jdbc` URL.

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

  @id:scn~persistence.gateway-persistence-configurer-accepts-the-gateways-answer-to-an-asynchronous-write~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Accept the gateway's answer to an asynchronous write
    Given the aggregate "Shipment" with identity "shipmentId" has asynchronous writes
    And the gateway answers every write without a row count
    When the application saves the shipment "s-1" in a transaction
    Then the transaction commits
    And every statement sent for the table "shipment" starts with "/* sgc: async */"

  @id:scn~persistence.gateway-persistence-configurer-checks-the-row-count-of-a-synchronous-write~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Check the row count of a synchronous write
    Given the aggregate "Customer" with identity "customerId" has synchronous writes
    And the gateway answers every write without a row count
    When the application saves the customer "c-1" in a transaction
    Then the transaction fails because no row was written

  @id:scn~persistence.gateway-persistence-configurer-refuses-a-version-attribute-of-an-aggregate-with-asynchronous-writes~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Refuse a version attribute of an aggregate with asynchronous writes
    Given the aggregate "VersionedShipment" with identity "shipmentId" has asynchronous writes
    When Hibernate starts with the entity "VersionedShipment", which has a version attribute
    Then Hibernate refuses to start with the error "E-SGR-HIB-1"

  @id:scn~persistence.gateway-persistence-configurer-refuses-a-transaction-with-asynchronous-and-synchronous-writes~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Refuse a transaction with asynchronous and synchronous writes
    Given the aggregate "Shipment" with identity "shipmentId" has asynchronous writes
    And the aggregate "Customer" with identity "customerId" has synchronous writes
    When the application saves the shipment "s-1" and the customer "c-1" in one transaction
    Then the transaction is refused with the error "E-SGR-HIB-2"
    And no statement is sent for the table "customer"

  @id:scn~persistence.gateway-persistence-configurer-warns-of-asynchronous-writes-behind-an-sgc-jdbc-url~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Warn of asynchronous writes behind an sgc-jdbc URL
    Given the aggregate "Shipment" with identity "shipmentId" has asynchronous writes
    And the data source URL "jdbc:sgc://gateway.example:8765/shop"
    When Hibernate is configured for the semantic graph
    Then the application is warned with "W-SGR-HIB-1"

  @id:scn~persistence.gateway-persistence-configurer-writes-asynchronously-through-the-gateways-postgresql-protocol~1
  # Covers: req~persist-aggregates-through-the-gateway-with-hibernate~1
  # Needs: at
  Scenario: Write asynchronously through the gateway's PostgreSQL protocol without a warning
    Given the aggregate "Shipment" with identity "shipmentId" has asynchronous writes
    And the data source URL "jdbc:postgresql://gateway.example:5432/shop"
    When Hibernate is configured for the semantic graph
    Then the application is not warned

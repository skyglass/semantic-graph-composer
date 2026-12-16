Feature: test-gateway-provider
  A client application's tests must be able to write and read its aggregates through a real SQL Gateway Composer with
  one annotation, each test class in a schema and role of its own, and be told what to do when no gateway is available.

  @id:scn~persistence.test-gateway-provider-writes-and-reads-an-aggregate-through-the-gateway~1
  # Covers: req~test-a-client-application-through-the-gateway~1
  # Needs: at
  Scenario: Write and read an aggregate through the gateway in a test
    Given a test class annotated with @SemanticGraphTest
    And the customer "c-1" is not stored in its schema
    When the test saves the customer "c-1" named "Ada" and reads it back
    Then it reads the customer "c-1" named "Ada" through the gateway

  @id:scn~persistence.test-gateway-provider-gives-each-test-class-its-own-schema~1
  # Covers: req~test-a-client-application-through-the-gateway~1
  # Needs: at
  Scenario: Give each test class a schema of its own
    Given two test classes annotated with @SemanticGraphTest
    When each test class saves the customer "c-1"
    Then each test class finds one customer "c-1", in a schema of its own

  @id:scn~persistence.test-gateway-provider-refuses-a-test-without-a-gateway~1
  # Covers: req~test-a-client-application-through-the-gateway~1
  # Needs: at
  Scenario: Refuse a test without a gateway
    Given a test class annotated with @SemanticGraphTest
    And no gateway jar is named
    When the test starts
    Then it is refused with E-SGR-TEST-1
    And the mitigation says to build the pinned gateway with scripts/build-pinned-gateway.sh

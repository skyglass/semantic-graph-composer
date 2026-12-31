Feature: opencypher-query-parser
  A read-only question in a subset of openCypher, in the ontology's names, is parsed into one semantic query and answered by the database plugin's SQL; a construct outside the subset is refused with its error and mitigation.

  @id:scn~translation.opencypher-query-parser-answers-a-path-as-the-semantic-query-does~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Answer a path in openCypher as the same semantic query does
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    When the openCypher query "MATCH (a:Account {accountNumber: $number})-[:paidTo*]->(b:Account) RETURN DISTINCT b.accountNumber" is parsed with "number" as "a1"
    Then it is the semantic query that starts at "Account" where "accountNumber" is "a1", follows "paidTo" any number of steps, and selects "accountNumber"

  @id:scn~translation.opencypher-query-parser-binds-a-literal-as-a-parameter~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Bind a literal of the query text as a parameter
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    When the openCypher query "MATCH (a:Account) WHERE a.accountNumber = 'a1\\' OR \\'1\\'=\\'1' RETURN DISTINCT a.accountNumber" is parsed
    And the query is translated into SQL
    Then the SQL has no text of the query and binds the parameter "a1' OR '1'='1"

  @id:scn~translation.opencypher-query-parser-bounds-a-path-by-its-maximum~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Bound a path by its maximum
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    When the openCypher query "MATCH (a:Account {accountNumber: $number})-[:paidTo*1..3]->(b:Account) RETURN DISTINCT b.accountNumber" is parsed with "number" as "a1"
    Then it follows "paidTo" from 1 to 3 steps

  @id:scn~translation.opencypher-query-parser-answers-an-undirected-pattern-of-a-symmetric-relationship~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Answer an undirected pattern of a symmetric relationship both ways
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the symmetric relationship "coOwnerOf" from "Customer" to many "Customer"
    When the openCypher query "MATCH (a:Customer {fullName: $name})-[:coOwnerOf]-(b:Customer) RETURN DISTINCT b.fullName" is parsed with "name" as "Ada"
    Then it follows "coOwnerOf" one step

  @id:scn~translation.opencypher-query-parser-refuses-an-undirected-pattern-of-a-directed-relationship~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Refuse an undirected pattern of a relationship that is not symmetric
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    When the openCypher query "MATCH (a:Account)-[:paidTo]-(b:Account) RETURN DISTINCT b.accountNumber" is parsed
    Then the query is refused with "E-SGR-TRN-11"

  @id:scn~translation.opencypher-query-parser-refuses-a-construct-outside-the-subset~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Refuse a construct outside the subset, naming it
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    When the openCypher query "<query>" is parsed
    Then the query is refused with "<error>" naming "<construct>"

    Examples:
      | query | error | construct |
      | OPTIONAL MATCH (a:Account) RETURN DISTINCT a.accountNumber | E-SGR-TRN-8 | OPTIONAL MATCH |
      | MATCH (a:Account) RETURN DISTINCT count(a) | E-SGR-TRN-8 | count |
      | MATCH (a:Account) RETURN DISTINCT a.accountNumber ORDER BY a.accountNumber | E-SGR-TRN-8 | ORDER BY |
      | CREATE (a:Account {accountNumber: 'a9'}) | E-SGR-TRN-8 | CREATE |
      | MATCH (a:Account) RETURN a.accountNumber | E-SGR-TRN-9 | DISTINCT |
      | MATCH (a:Account)-[:paidTo]->(b:Account) RETURN DISTINCT a.accountNumber, b.accountNumber | E-SGR-TRN-10 | a |
      | MATCH (a:Account)-[:paidTo*2..]->(b:Account) RETURN DISTINCT b.accountNumber | E-SGR-TRN-6 | paidTo |

  @id:scn~translation.opencypher-query-parser-refuses-a-path-of-any-length-a-plugin-does-not-declare~1
  # Covers: req~answer-graph-queries-in-a-subset-of-opencypher~1
  # Needs: at
  Scenario: Refuse a path of any length on a plugin that does not declare it
    Given the aggregate "Account" with identity "accountId" and attribute "accountNumber" of type "TEXT"
    And the transitive relationship "paidTo" from "Account" to many "Account"
    And a database plugin "Plain" that does not declare paths of any length
    When the openCypher query "MATCH (a:Account)-[:paidTo*]->(b:Account) RETURN DISTINCT b.accountNumber" is parsed
    And the query is translated into SQL by "Plain"
    Then the translation is refused with "E-SGR-SQL-13" naming "Plain"

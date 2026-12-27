Feature: transitive-query-translator
  A semantic query that follows a relationship over any number of steps must translate into recursive SQL over the relational schema that keeps the set of identities it reached, so that every database with recursive SQL answers it, a cycle ends it, and the client application may bound its length.

  @id:scn~translation.transitive-query-translator-translates-a-path-of-any-length-into-the-reached-set~1
  # Covers: req~follow-transitive-relationships-with-recursive-sql~1
  # Needs: at
  Scenario: Translate a path of any length into the set of reached identities
    Given the aggregate "Category" with identity "categoryId" and attribute "title" of type "TEXT"
    And the transitive relationship "partOf" from "Category" to one "Category"
    And the query starts at "Category" where "title" is "Espresso"
    And the query follows "partOf"
    And the query selects "title"
    When the query is translated into SQL
    Then the SQL is a recursive query over "category"."part_of_id" that keeps the reached identities with "UNION"
    And it filters with the parameter "Espresso" and selects "title" of the reached "category"

  @id:scn~translation.transitive-query-translator-bounds-a-path-by-its-maximum~1
  # Covers: req~follow-transitive-relationships-with-recursive-sql~1
  # Needs: at
  Scenario: Bound a path by its maximum number of steps
    Given the aggregate "Category" with identity "categoryId" and attribute "title" of type "TEXT"
    And the transitive relationship "partOf" from "Category" to one "Category"
    And the query starts at "Category" where "title" is "Espresso"
    And the query follows "partOf" from 1 to 3 steps
    And the query selects "title"
    When the query is translated into SQL
    Then the SQL is a recursive query that stops after 3 steps

  @id:scn~translation.transitive-query-translator-refuses-a-path-that-starts-after-the-first-step~1
  # Covers: req~follow-transitive-relationships-with-recursive-sql~1
  # Needs: at
  Scenario: Refuse a path that starts after its first step
    Given the aggregate "Category" with identity "categoryId" and attribute "title" of type "TEXT"
    And the transitive relationship "partOf" from "Category" to one "Category"
    And the query starts at "Category" where "title" is "Espresso"
    And the query follows "partOf" from 2 to 3 steps
    When the query is translated into SQL
    Then the translation is refused with "E-SGR-TRN-6"

  @id:scn~translation.transitive-query-translator-follows-a-symmetric-relationship-both-ways~1
  # Covers: req~follow-transitive-relationships-with-recursive-sql~1
  # Needs: at
  Scenario: Follow a symmetric relationship both ways
    Given the aggregate "Customer" with identity "customerId" and attribute "fullName" of type "TEXT"
    And the symmetric relationship "coOwnerOf" from "Customer" to many "Customer"
    And the query starts at "Customer" where "fullName" is "Ada"
    And the query follows "coOwnerOf" any number of steps
    And the query selects "fullName"
    When the query is translated into SQL
    Then the SQL reads the link table "customer_co_owner_of" from "source_id" to "target_id" and from "target_id" to "source_id"

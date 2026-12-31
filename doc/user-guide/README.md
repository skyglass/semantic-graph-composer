# User Guide

## Add the library

```xml
<dependency>
    <groupId>net.skycomposer.semanticgraph</groupId>
    <artifactId>semantic-graph-annotations</artifactId>
    <version>${semantic-graph.version}</version>
</dependency>
<dependency>
    <!-- Spring Boot; brings the model, the translator, and the Hibernate settings -->
    <groupId>net.skycomposer.semanticgraph</groupId>
    <artifactId>semantic-graph-spring</artifactId>
    <version>${semantic-graph.version}</version>
</dependency>
```

Run the processor in the build. Since JDK 23, javac runs no processor it is not told about:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <annotationProcessorPaths>
            <path>
                <groupId>net.skycomposer.semanticgraph</groupId>
                <artifactId>semantic-graph-processor</artifactId>
                <version>${semantic-graph.version}</version>
            </path>
        </annotationProcessorPaths>
    </configuration>
</plugin>
```

## Describe the subject area

```java
@Ontology(namespace = "https://shop.example/ontology#", prefix = "shop")
package com.example.shop;
```

```java
@Aggregate
@Concept(definition = "A person or company that buys from the shop")
public class Customer {
    @Identity String customerId;
    @Attribute(required = true) String fullName;
    @Relation(inverse = "placedBy") List<Order> placed;
    @Relation Address livesAt;                    // a @ValueObject: a JSON column
}

@Concept(definition = "A customer with a yearly contract", broader = Customer.class)
public class PremiumCustomer { }                  // taxonomy only, no table

@Aggregate
@AsynchronousWrites                               // written with /* sgc: async */
public class Order {
    @Identity String orderId;
    @Attribute BigDecimal total;
    @Relation List<Product> contains;
}
```

The build writes `META-INF/semantic-graph/semantic-model.json` and the ontology
`META-INF/semantic-graph/semantic-model.ttl`, which Protégé or any triple store opens. A model that cannot be stored
fails the build with an error such as:

```text
E-SGR-MOD-2: The aggregate 'Customer' (com.example.shop.Customer) has no identity. Mitigation: Annotate exactly one field with @Identity.
```

When the project generates its model from `doc/model.md` with `semantic-graph-maven-plugin`, its `check` goal also
compares that domain model with the compiled one, so the two never drift: a concept, member, relationship, or rule
of `model.md` that no class declares fails the build, and so does one that a hand-written subclass annotates but
`model.md` does not list. An implemented row of a Code Mapping table must name types and paths that exist:

```text
E-SGR-GEN-10: The annotated class com.example.shop.Customer declares the member discount of Customer, which no domain model lists. Mitigation: Add it to the domain model's Concepts table or Rules, or remove its annotation.
```

Without `@Ontology`, the namespace is `urn:semantic-graph:<package>#`, or the processor options
`-Asemanticgraph.namespace=<iri>` and `-Asemanticgraph.prefix=<prefix>`.

## Use the sgc-jdbc driver

`sgc-jdbc` is the JDBC driver of SQL Gateway Composer. It is not published yet; build it from the reference
project at the commit this library is checked against, the one in `sql-gateway-composer.commit` of this repository
(`scripts/build-pinned-gateway.sh` does the same):

```shell
git clone https://github.com/skyglass/sql-gateway-composer.git
cd sql-gateway-composer && git checkout <the commit in sql-gateway-composer.commit>
./mvnw -pl sgc-jdbc -am install -DskipTests
```

```xml
<dependency>
    <groupId>net.skycomposer.sgc</groupId>
    <artifactId>sgc-jdbc</artifactId>
    <version>0.1.2</version>
    <scope>runtime</scope>
</dependency>
```

```properties
spring.datasource.url=jdbc:sgc://gateway.example:8765/shop
spring.datasource.username=shop-app
spring.datasource.password=${SHOP_APP_SECRET}
spring.datasource.driver-class-name=net.skycomposer.sgc.jdbc.SgcDriver
```

**Experimental, not part of the product in this phase:** the Hibernate settings below are kept for tests and
experiments; save and find aggregates with `SemanticGraphRepositories` instead. With an `sgc-jdbc` URL, Hibernate gets the PostgreSQL dialect, and every write of an `@AsynchronousWrites`
aggregate is sent with the gateway's `/* sgc: async */` marker. The gateway reads the marker only on its PostgreSQL
port for now (RI-10), and warns with `W-SGR-HIB-1` at startup otherwise: an application with `@AsynchronousWrites` aggregates connects with PostgreSQL's driver,
`jdbc:postgresql://gateway.example:5432/shop?sslmode=verify-full&channelBinding=disable`. Hibernate accepts the
gateway's answer to an asynchronous write, which has no row count, and refuses at startup an `@AsynchronousWrites`
aggregate with a `@Version` attribute (`E-SGR-HIB-1`); a transaction that writes an `@AsynchronousWrites` aggregate
and another aggregate is refused before the second write is sent (`E-SGR-HIB-2`): write them in separate transactions.
A dialect or statement inspector that you set
yourself wins. Without Spring Boot, set
`hibernate.session_factory.statement_inspector=net.skycomposer.semanticgraph.hibernate.SemanticGraphStatementInspector`.

## Ask semantic queries

```java
@Autowired SemanticGraphTemplate semanticGraph;

SemanticQuery query = SemanticQuery.from("Customer").where("fullName", "Ada")
        .follow("placed").follow("contains").select("title");
List<Map<String, Object>> rows = semanticGraph.query(query);   // SQL joins
```

The values of a semantic query stay bound parameters (`?`), never written into the SQL.

## Ask graph questions in openCypher

Add `semantic-graph-opencypher` and ask the same question in a read-only subset of openCypher. It is parsed into the
same semantic query and answered by your database plugin's SQL over the generated tables, under the same limits; no
graph extension is needed in the database:

```java
List<Map<String, Object>> sameRows = semanticGraph.query("openCypher",
        "MATCH (c:Customer {fullName: $name})-[:placed]->(o:Order)-[:contains]->(p:Product)"
                + " RETURN DISTINCT p.title", Map.of("name", "Ada"));
```

The subset is one `MATCH` of a path: a label per node, one relationship type per step (its name, `placed`, or its
edge label, `PLACED`), to the right, or without a direction for a symmetric relationship, a length such as `*` or
`*1..3`, equality filters on the start node (`{...}` or `WHERE ... AND ...`), and `RETURN DISTINCT` of the last
node's attributes. Every literal becomes a bound parameter. Anything else is refused before the database is asked:

| Code | Refused |
|---|---|
| `E-SGR-TRN-8` | a construct outside the subset, named: `OPTIONAL MATCH`, `ORDER BY`, `CREATE`, a function such as `count`, `OR`, ... |
| `E-SGR-TRN-9` | `RETURN` without `DISTINCT` |
| `E-SGR-TRN-10` | attributes of a node other than the last |
| `E-SGR-TRN-11` | a step to the left, or without a direction on a relationship that is not symmetric |
| `E-SGR-TRN-12` | a language of that name that is not on the class path |
| `E-SGR-TRN-13` | a parameter without a value |
| `E-SGR-TRN-14` | a node whose label is not the target of its relationship |
| `E-SGR-TRN-15` | text that is not openCypher |
| `E-SGR-SQL-13` | a path of more than one step on a database plugin that does not declare paths of any length |

`semanticGraph.translator().toCypher(query)` shows a semantic query in openCypher; parsing it gives back the same
question.

A transitive relationship (`@Relation(transitive = true)`) is followed any number of steps, in SQL too: a recursive
query that keeps the set of accounts, categories, or other identities it reached, so a cycle ends it. Any relationship
can be followed a chosen number of steps:

```java
SemanticQuery.from("Customer").where("fullName", "Ada").follow("owns")
        .follow("paidTo", PathLength.anyNumber())        // or PathLength.between(1, 3)
        .select("accountNumber");
```

A symmetric relationship is followed both ways, and a deleted aggregate is left out of the answer while a path still
continues through it. A path that starts after its first step (`PathLength.between(2, 5)`) is refused with
`E-SGR-TRN-6`, a maximum below the minimum with `E-SGR-TRN-7`.

Three limits guard against a runaway question:

| Setting | Default | Refusal |
|---|---|---|
| `semantic-graph.query.max-rows` | 10000 | `E-SGR-SPR-34` when the answer has more rows |
| `semantic-graph.query.max-path-length` | 50 | `E-SGR-SPR-33` when a path's maximum is larger |
| `semantic-graph.query.statement-timeout` | 30s | `E-SGR-SPR-35` when a query with a path runs longer |

A path without a maximum is bound by the statement timeout; outside Spring Boot, pass `QueryLimits` to
`SemanticGraphTemplate`.

## Create the schemas

`semanticGraph.createRelationalSchema()` applies the generated statements; it can run again without effect.

## Save aggregates

* [The Aggregate Repository](aggregate-repository.md): save, find, and delete aggregates, asynchronous writes and
  their outcome, domain events, clients of earlier releases, native queries, and every error code, in Money Trail's
  words.

## Deployment

* [Deploy Safely](deploy-safely.md): the deployment pipeline to AWS, with no secret in git, GitHub, a command line, or
  the AI agent's context.
* [Workspace Studio](workspace-studio.md): run the studio, and register, connect a repository, and watch changes go live in
  the specification studio and the deployed application.

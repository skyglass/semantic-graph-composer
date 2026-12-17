package net.skycomposer.semanticgraph.translator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.sql.spi.GraphSqlQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.model.Names;

class SemanticGraphTranslatorTest {
    private final SemanticGraphTranslator shop = new SemanticGraphTranslator(ModelBuilder.shop()
            .valueObject("Address", "city", "TEXT").relation("shipTo", "Order", "Address", Cardinality.ONE, false)
            .relation("referredBy", "Customer", "Customer", Cardinality.OPTIONAL, false).build(),
            new PostgresqlDatabase(), Optional.of("sales"), "shop_graph");

    @Test
    // [utest -> dsn~concepts-mapped-to-tables-and-link-tables~1]
    // [utest -> dsn~references-between-aggregates-by-identity-only~1]
    void translatesTablesReferenceColumnsLinkTablesAndValueObjectsWithoutForeignKeys() {
        final List<String> ddl = this.shop.relationalSchema();

        assertThat(ddl).contains("""
                CREATE TABLE IF NOT EXISTS "sales"."customer" (
                    "customer_id" TEXT PRIMARY KEY,
                    "full_name" TEXT,
                    "referred_by_id" TEXT
                )""", "CREATE INDEX IF NOT EXISTS \"customer_referred_by_id_idx\" ON \"sales\".\"customer\" (\"referred_by_id\")",
                """
                CREATE TABLE IF NOT EXISTS "sales"."order" (
                    "order_id" TEXT PRIMARY KEY,
                    "total" NUMERIC,
                    "ship_to" JSONB NOT NULL
                )""", "CREATE INDEX IF NOT EXISTS \"order_contains_target_id_idx\" ON \"sales\".\"order_contains\" (\"target_id\")");
        assertThat(ddl).noneMatch(statement -> statement.contains("REFERENCES") || statement.contains("\"address\""));
    }

    @Test
    // [utest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    void createsEachGraphLabelOnceAndWrapsCypherForApacheAge() {
        assertThat(this.shop.graphSchema()).hasSize(1 + 3 + 3).allMatch(s -> s.contains("WHERE NOT EXISTS"));

        final GraphSqlQuery age = this.shop.toGraphSql(SemanticQuery.from("Customer").where("fullName", "O'Hara")
                .follow("placed").select("orderId", "total"));

        assertThat(age.sql()).isEqualTo("""
                SELECT * FROM ag_catalog.cypher('shop_graph', $$
                MATCH (n0:Customer)-[:PLACED]->(n1:Order)
                WHERE n0.fullName = $p0
                RETURN DISTINCT n1.orderId AS orderId, n1.total AS total
                $$, ?) AS ("orderId" ag_catalog.agtype, "total" ag_catalog.agtype)""");
        assertThat(age.parameters()).contains("{\"p0\": \"O'Hara\"}");
    }

    @Test
    // [utest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    void keepsAValueThatWouldEndTheQuotedQueryOutOfTheSql() {
        final String value = "a\\b\"$$) AS (x int); --";
        final GraphSqlQuery age = this.shop.toGraphSql(SemanticQuery.from("Customer").where("fullName", value)
                .select("customerId"));

        assertThat(age.sql()).doesNotContain("x int").isEqualTo("""
                SELECT * FROM ag_catalog.cypher('shop_graph', $$
                MATCH (n0:Customer)
                WHERE n0.fullName = $p0
                RETURN DISTINCT n0.customerId AS customerId
                $$, ?) AS ("customerId" ag_catalog.agtype)""");
        assertThat(age.parameters()).contains("{\"p0\": \"a\\\\b\\\"$$) AS (x int); --\"}");
    }

    @Test
    // [utest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    void hasNoParameterMapForAQueryWithoutValues() {
        final GraphSqlQuery age = this.shop.toGraphSql(SemanticQuery.from("Customer").select("customerId"));

        assertThat(age.sql()).endsWith("$$) AS (\"customerId\" ag_catalog.agtype)");
        assertThat(age.parameters()).isEmpty();
    }

    @Test
    // [utest -> dsn~one-semantic-query-two-translations~1]
    void answersTheSameQuestionInSqlAndCypher() {
        final SemanticQuery referrers = SemanticQuery.from("Customer").where("customerId", "c-7").follow("referredBy");

        final SqlQuery sql = this.shop.toSql(referrers);

        assertThat(sql.statement()).isEqualTo("""
                SELECT DISTINCT t1."customer_id" AS "customerId", t1."full_name" AS "fullName"
                FROM "customer" t0
                JOIN "customer" t1 ON t1."customer_id" = t0."referred_by_id"
                WHERE t0."customer_id" = ?""");
        assertThat(sql.parameters()).containsExactly("c-7");
        assertThat(this.shop.toCypher(referrers).cypher()).isEqualTo("""
                MATCH (n0:Customer)-[:REFERRED_BY]->(n1:Customer)
                WHERE n0.customerId = $p0
                RETURN DISTINCT n1.customerId AS customerId, n1.fullName AS fullName""");
    }

    @Test
    void refusesUnknownConceptsAttributesRelationshipsAndValueObjects() {
        assertThatThrownBy(() -> this.shop.toSql(SemanticQuery.from("Basket"))).isInstanceOf(SemanticGraphException.class)
                .hasMessageStartingWith("E-SGR-TRN-1: ").hasMessageContaining("Customer, Order, Product");
        assertThatThrownBy(() -> this.shop.toCypher(SemanticQuery.from("Customer").where("age", 3)))
                .hasMessageStartingWith("E-SGR-TRN-2: ");
        assertThatThrownBy(() -> this.shop.toCypher(SemanticQuery.from("Customer").follow("bought")))
                .hasMessageStartingWith("E-SGR-TRN-3: ").hasMessageContaining("placed");
        assertThatThrownBy(() -> this.shop.toSql(SemanticQuery.from("Order").follow("shipTo")))
                .hasMessageStartingWith("E-SGR-TRN-4: ");
    }

    @Test
    void namesInSnakeCase() {
        assertThat(Names.snake("CustomerOrder")).isEqualTo("customer_order");
        assertThat(Names.snake("HTTPRequest")).isEqualTo("http_request");
        assertThat(Names.snake("partOf")).isEqualTo("part_of");
    }
}

package net.skycomposer.semanticgraph.translator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.QueryLanguages;
import net.skycomposer.semanticgraph.model.query.QueryPath;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.model.Names;

class SemanticGraphTranslatorTest {
    private final SemanticGraphTranslator shop = new SemanticGraphTranslator(ModelBuilder.shop()
            .valueObject("Address", "city", "TEXT").relation("shipTo", "Order", "Address", Cardinality.ONE, false)
            .relation("referredBy", "Customer", "Customer", Cardinality.OPTIONAL, false).build(),
            new PostgresqlDatabase(), Optional.of("sales"));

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

    // [utest -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    @Test
    void parsingTheCypherItShowsGivesBackTheSameQuery() {
        final SemanticQuery query = SemanticQuery.from("Customer").where("fullName", "O'Hara").follow("placed")
                .select("orderId", "total");
        final GraphQuery shown = this.shop.toCypher(query);

        final SemanticQuery parsed = QueryLanguages.named("openCypher", getClass().getClassLoader())
                .parse(this.shop.model(), shown.cypher(), shown.parameters());

        // The same path once resolved: a step without a length is one step of a relationship that is not transitive.
        assertThat(QueryPath.resolve(this.shop.model(), parsed)).usingRecursiveComparison()
                .isEqualTo(QueryPath.resolve(this.shop.model(), query));
        assertThat(this.shop.toSql(parsed)).isEqualTo(this.shop.toSql(query));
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

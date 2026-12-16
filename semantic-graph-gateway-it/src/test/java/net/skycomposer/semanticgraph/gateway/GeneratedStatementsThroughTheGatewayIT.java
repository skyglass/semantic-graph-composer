package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.Types;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.sql.DataSource;

import org.hibernate.SessionFactory;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;

import net.skycomposer.semanticgraph.gateway.GatewayEnvironment.TestSchema;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.sql.PostgresqlDialect;

/**
 * The generated statements through a real SQL Gateway Composer in front of PostgreSQL with Apache AGE
 * ({@code prove-the-generated-statements-through-a-real-gateway}): the relational schema and the property graph apply
 * twice, a semantic query answers the same rows from SQL and from the graph, and Hibernate writes an aggregate with
 * asynchronous writes as the gateway's asynchronous write, refused in a transaction with a synchronous write. The
 * schemas and queries go through `sgc-jdbc`; the gateway's answers to the markers are proven by
 * {@link RealGatewayContractIT}; the asynchronous writes through the gateway's PostgreSQL protocol, the only
 * one on which the gateway reads the `sgc:` markers (open issue OI-12).
 */
@ExtendWith(GatewayEnvironment.Extension.class)
class GeneratedStatementsThroughTheGatewayIT {
    private static final Duration APPLIED = Duration.ofSeconds(30);

    private static TestSchema shop;
    private static DataSource dataSource;
    private static DataSource postgresql;
    private static JdbcTemplate jdbc;
    private static SemanticGraphTemplate template;
    private static SemanticGraphTemplate graphTemplate;
    private static SessionFactory hibernate;

    @BeforeAll
    static void connectThroughTheGateway() {
        shop = GatewayEnvironment.shared().isolated("shop");
        dataSource = shop.dataSource();
        postgresql = shop.postgresqlDataSource();
        jdbc = new JdbcTemplate(dataSource);
        template = new SemanticGraphTemplate(jdbc, new SemanticGraphTranslator(ShopModel.MODEL,
                new PostgresqlDialect(), Optional.of(shop.schema()), shop.graph()));
        graphTemplate = new SemanticGraphTemplate(new JdbcTemplate(postgresql), new SemanticGraphTranslator(
                ShopModel.MODEL, new PostgresqlDialect(), Optional.of(shop.schema()), shop.graph()));
        template.createRelationalSchema();
        final Map<String, Object> settings = new HashMap<>();
        SemanticGraphHibernateProperties.apply(settings, shop.postgresqlUrl(), ShopModel.MODEL);
        settings.put(AvailableSettings.DEFAULT_SCHEMA, shop.schema());
        // W-SGC-96 answers every asynchronous write; RealGatewayContractIT asserts it instead of printing it.
        settings.put(AvailableSettings.LOG_JDBC_WARNINGS, false);
        final Configuration configuration = new Configuration().addAnnotatedClass(Product.class)
                .addAnnotatedClass(Customer.class);
        settings.forEach(configuration.getProperties()::put);
        configuration.getProperties().put(AvailableSettings.JAKARTA_NON_JTA_DATASOURCE, postgresql);
        hibernate = configuration.buildSessionFactory();
    }

    @AfterAll
    static void closeHibernate() {
        if (hibernate != null) {
            hibernate.close();
        }
    }

    // [itest -> dsn~every-statement-through-sql-gateway-composer~1]
    @Test
    void appliesTheRelationalSchemaOfAThreeAggregateModelTwice() {
        template.createRelationalSchema();
        template.createRelationalSchema();
        assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = ?",
                String.class, shop.schema()))
                .contains("customer", "product", "shipment", "shipment_products");
    }

    // [itest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    @Test
    void answersASemanticQueryWithTheSameRowsFromSqlAndFromTheGraph() {
        template.createGraphSchema();
        template.createGraphSchema();
        final String run = UUID.randomUUID().toString();
        final String name = "Ada O'Hara \"$$) " + run;
        final JdbcTemplate overPostgresql = new JdbcTemplate(postgresql);
        for (final String customer : List.of("c-1-" + run, "c-2-" + run)) {
            jdbc.update("INSERT INTO " + shop.schema() + ".customer (customer_id, full_name) VALUES (?, ?)", customer, name);
            overPostgresql.queryForList("SELECT * FROM ag_catalog.cypher('" + shop.graph() + "', $$ CREATE"
                    + " (:Customer {customerId: $customerId, fullName: $fullName}) $$, ?) AS (v ag_catalog.agtype)",
                    new SqlParameterValue(Types.OTHER, "{\"customerId\": \"" + customer + "\", \"fullName\": \""
                            + name.replace("\"", "\\\"") + "\"}"));
        }
        jdbc.update("INSERT INTO " + shop.schema() + ".customer (customer_id, full_name) VALUES (?, ?)", "c-3-" + run, "Grace " + run);

        final SemanticQuery query = SemanticQuery.from("Customer").where("fullName", name);
        final List<List<String>> fromSql = values(template.query(query));
        // Graph queries go through the gateway's PostgreSQL protocol until sgc-jdbc binds the parameter map (OI-13).
        final List<List<String>> fromGraph = values(graphTemplate.queryGraph(query));

        assertThat(fromSql).hasSize(2).containsExactlyInAnyOrderElementsOf(fromGraph);
    }

    // [itest -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    // [itest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    @Test
    void theGatewayBindsTheParameterMapOfAGraphQueryFromSgcJdbcAsText() {
        // A contract with the gateway (ADR-32, OI-13): when this fails, sgc-jdbc can carry graph queries.
        assertThatThrownBy(() -> template.queryGraph(SemanticQuery.from("Customer").where("fullName", "any")))
                .hasStackTraceContaining("cypher(unknown, unknown, character varying) does not exist");
    }

    // [itest -> dsn~property-graph-on-postgresql-with-apache-age~1]
    @Test
    void refusesAnAsynchronousGraphWrite() throws SQLException {
        // A contract with the gateway (ADR-32, OI-13): when this fails, graph writes can go to the write log.
        template.createGraphSchema();
        try (Connection connection = postgresql.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("/* sgc: async */ SELECT * FROM"
                    + " ag_catalog.cypher('" + shop.graph() + "', $$ CREATE (:Customer {customerId: $p0})"
                    + " $$, ?) AS (v ag_catalog.agtype)")) {
                statement.setObject(1, "{\"p0\": \"c-async\"}", Types.OTHER);
                assertThatThrownBy(statement::execute).hasMessageStartingWith("ERROR: E-SGC-93");
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void writesAnAggregateWithAsynchronousWritesAsTheGatewaysAsynchronousWrite() {
        final String product = "p-" + UUID.randomUUID();
        hibernate.inTransaction(session -> session.persist(new Product(product)));
        await("the gateway's apply of " + product).atMost(APPLIED).until(() -> products(product) == 1);
    }

    // [itest -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    @Test
    void refusesATransactionWithAsynchronousAndSynchronousWritesBeforeTheSynchronousOneIsSent() {
        final String refused = "p-" + UUID.randomUUID();
        final String customer = "c-" + UUID.randomUUID();
        assertThatThrownBy(() -> hibernate.inTransaction(session -> {
            session.persist(new Product(refused));
            session.persist(new Customer(customer));
        })).isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-HIB-2");

        final String later = "p-" + UUID.randomUUID();
        hibernate.inTransaction(session -> session.persist(new Product(later)));
        await("the gateway's apply of " + later).atMost(APPLIED).until(() -> products(later) == 1);
        assertThat(products(refused)).as("the rolled back asynchronous write").isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + shop.schema() + ".customer WHERE customer_id = ?", Integer.class,
                customer)).isZero();
    }

    private static int products(final String product) {
        return jdbc.queryForObject("SELECT count(*) FROM " + shop.schema() + ".product WHERE product_id = ?", Integer.class, product);
    }

    /** @return each row's values in column order, Apache AGE's agtype strings without their quotes */
    private static List<List<String>> values(final List<Map<String, Object>> rows) {
        return rows.stream().map(row -> row.values().stream().map(value -> {
            final String text = String.valueOf(value);
            // An agtype string is a JSON string: quoted, with its quotes and backslashes escaped.
            return text.length() > 1 && text.startsWith("\"") && text.endsWith("\"")
                    ? text.substring(1, text.length() - 1).replaceAll("\\\\(.)", "$1") : text;
        }).toList()).toList();
    }
}

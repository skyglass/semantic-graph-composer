package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.HashMap;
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
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * The generated statements through a real SQL Gateway Composer in front of PostgreSQL
 * ({@code prove-the-generated-statements-through-a-real-gateway}): the relational schema applies twice, and Hibernate
 * writes an aggregate with
 * asynchronous writes as the gateway's asynchronous write, refused in a transaction with a synchronous write. The
 * schemas and queries go through `sgc-jdbc`; the gateway's answers to the markers are proven by
 * {@link RealGatewayContractIT}; the asynchronous writes through the gateway's PostgreSQL protocol, the only
 * one on which the gateway reads the `sgc:` markers (open issue OI-12).
 */
@SemanticGraphTest(schema = "shop")
class GeneratedStatementsThroughTheGatewayIT {
    private static final Duration APPLIED = Duration.ofSeconds(30);

    private static TestSchema shop;
    private static DataSource dataSource;
    private static DataSource postgresql;
    private static JdbcTemplate jdbc;
    private static SemanticGraphTemplate template;
    private static SessionFactory hibernate;

    @BeforeAll
    static void connectThroughTheGateway(final TestSchema schema) {
        shop = schema;
        dataSource = shop.dataSource();
        postgresql = shop.postgresqlDataSource();
        jdbc = new JdbcTemplate(dataSource);
        template = new SemanticGraphTemplate(jdbc, new SemanticGraphTranslator(ShopModel.MODEL,
                new PostgresqlDatabase(), Optional.of(shop.schema())));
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
}

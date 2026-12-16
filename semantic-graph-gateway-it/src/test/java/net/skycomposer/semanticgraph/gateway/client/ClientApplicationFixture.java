package net.skycomposer.semanticgraph.gateway.client;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.gateway.ShopModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.sql.PostgresqlDialect;

/**
 * The test of a client application, run by the scenarios of {@code test-gateway-provider} through JUnit's test kit,
 * not by the build itself: it saves a customer through the gateway in its test class's schema and reads it back.
 */
public abstract class ClientApplicationFixture {
    /**
     * What a test class saw.
     *
     * @param schema the schema of the test class
     * @param before the customers with the identity before the save
     * @param read   the customers with the identity read back after the save
     */
    public record Outcome(String schema, int before, List<Map<String, Object>> read) {
    }

    /** The outcome of each test class that ran. */
    public static final Map<Class<?>, Outcome> OUTCOMES = new ConcurrentHashMap<>();
    /** The customer's identity the tests save. */
    public static volatile String customerId = "c-1";
    /** The customer's name the tests save. */
    public static volatile String fullName = "Ada";

    @Test
    void savesAndReadsACustomer(final TestSchema schema) {
        final JdbcTemplate jdbc = new JdbcTemplate(schema.dataSource());
        final SemanticGraphTemplate template = new SemanticGraphTemplate(jdbc, new SemanticGraphTranslator(
                ShopModel.MODEL, new PostgresqlDialect(), Optional.of(schema.schema()), schema.graph()));
        template.createRelationalSchema();
        final SemanticQuery customer = SemanticQuery.from("Customer").where("customerId", customerId);
        final int before = template.query(customer).size();
        jdbc.update("INSERT INTO " + schema.schema() + ".customer (customer_id, full_name) VALUES (?, ?)", customerId,
                fullName);
        OUTCOMES.put(getClass(), new Outcome(schema.schema(), before, template.query(customer)));
    }
}

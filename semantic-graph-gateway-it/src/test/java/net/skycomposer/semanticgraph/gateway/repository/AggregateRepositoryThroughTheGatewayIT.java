package net.skycomposer.semanticgraph.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The library's own repository through a real gateway with {@code @SemanticGraphTest}, without an ORM
 * ({@code write-aggregates-asynchronously-with-idempotency-keys}), and the gateway's answer to a resend with and
 * without an idempotency key.
 */
@SemanticGraphTest(schema = "payments")
class AggregateRepositoryThroughTheGatewayIT {
    private static final SemanticModel MODEL = new SemanticModel("urn:x#", "x", List.of(RepositoryModels.payment(
            "paymentId", "amount", Datatype.DECIMAL)), List.of());

    private static TestSchema payments;
    private static RecordingDataSource session;
    private static SemanticGraphRepository<Payment, String> repository;

    @BeforeAll
    static void openASession(final TestSchema schema) throws SQLException {
        payments = schema;
        session = new RecordingDataSource(schema.postgresqlDataSource());
        new SemanticGraphTemplate(new JdbcTemplate(session.dataSource()), new SemanticGraphTranslator(MODEL,
                new PostgresqlDatabase(), Optional.of(schema.schema()), schema.graph())).createRelationalSchema();
        repository = new SemanticGraphRepositories(session.dataSource(), MODEL, new PostgresqlDatabase(),
                Optional.of(schema.schema())).repository(Payment.class);
    }

    @AfterAll
    static void closeTheSession() {
        session.close();
    }

    // [itest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Test
    void savesAndFindsAnAggregateWithAsynchronousWrites() {
        final String identity = "p-" + UUID.randomUUID();
        final Payment payment = repository.save(new Payment(identity, 12));

        assertThat(payment.version).isOne();
        // The test gateway does not let the session's read wait for its asynchronous write yet (note for SQL Gateway
        // Composer), so the test waits for the apply.
        assertThat(await("the apply of " + identity).atMost(Duration.ofSeconds(30)).until(() -> repository.findById(
                identity), Optional::isPresent)).hasValueSatisfying(found -> {
            assertThat(found.amount).isEqualByComparingTo(BigDecimal.valueOf(12));
            assertThat(found.version).isOne();
        });
        assertThat(repository.findById("p-none")).isEmpty();
    }

    @Test
    void takesAResendWithoutAKeyAsANewTransaction() throws SQLException {
        final String identity = "p-" + UUID.randomUUID();
        // No ON CONFLICT: the gateway decides an asynchronous write from its grant snapshot and refuses one that reads
        // another relation, as ON CONFLICT does, with E-SGC-126 (since the pin 7d81688); the library never writes it.
        final String insert = "/* sgc: async */ INSERT INTO " + payments.schema() + ".payment (payment_id, amount)"
                + " VALUES (?, 1)";

        final List<String> first = sent(insert, identity);
        final List<String> second = sent(insert, identity);

        assertThat(first).singleElement().asString().contains("W-SGC-96").doesNotContain("already");
        assertThat(second).as("a resend without a key is a transaction of its own").singleElement().asString()
                .contains("W-SGC-96").doesNotContain("already");
    }

    /**
     * Where an application sees the gateway refuse a different transaction under a key it already has (E-SGC-131): in a
     * transaction of two statements, at the statement that carries the key or at COMMIT.
     */
    @Test
    void refusesADifferentTransactionUnderAUsedKeyAtCommit() throws SQLException {
        final String identity = "p-" + UUID.randomUUID();
        final String key = "Payment:" + identity + ":1";
        final String insert = "/* sgc: async key='" + key + "' */ INSERT INTO " + payments.schema()
                + ".payment (payment_id, amount) VALUES (?, %d)";
        final String second = "/* sgc: async */ UPDATE " + payments.schema()
                + ".payment SET amount = amount + %d WHERE payment_id = ?";

        assertThat(sentInOneTransaction(insert, second, identity, 1)).isEqualTo("committed");
        assertThat(sentInOneTransaction(insert, second, identity, 1)).as("the same transaction again is a resend")
                .isEqualTo("committed");
        assertThat(sentInOneTransaction(insert, second, identity, 2)).as("another value under the key")
                .startsWith("refused at commit").contains("E-SGC-131").contains(key);
    }

    private static String sentInOneTransaction(final String keyed, final String next, final String identity,
            final int amount) throws SQLException {
        try (Connection connection = payments.postgresqlDataSource().getConnection()) {
            connection.setAutoCommit(false);
            // The values are in the text: the gateway refuses a parameter bound in binary (E-PG-10), as setInt binds it.
            try (PreparedStatement first = connection.prepareStatement(keyed.formatted(amount));
                    PreparedStatement then = connection.prepareStatement(next.formatted(amount))) {
                first.setString(1, identity);
                first.executeUpdate();
                then.setString(1, identity);
                then.executeUpdate();
            } catch (final SQLException refused) {
                connection.rollback();
                return "refused at a statement: " + refused.getSQLState() + " " + refused.getMessage();
            }
            try {
                connection.commit();
                return "committed";
            } catch (final SQLException refused) {
                return "refused at commit: " + refused.getSQLState() + " " + refused.getMessage();
            }
        }
    }

    private static List<String> sent(final String sql, final String identity) throws SQLException {
        final List<String> warnings = new ArrayList<>();
        try (Connection connection = payments.postgresqlDataSource().getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, identity);
            statement.executeUpdate();
            // Without a transaction block the gateway answers the statement itself.
            for (SQLWarning warning = statement.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                warnings.add(warning.getMessage());
            }
            for (SQLWarning warning = connection.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                warnings.add(warning.getMessage());
            }
        }
        return warnings;
    }
}

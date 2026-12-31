package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import tools.jackson.databind.json.JsonMapper;

/**
 * Money Trail switches from release 1 to release 2 through a real gateway while clients of release 1 keep writing, and
 * a client of release 1 still answers its questions on the database of release 2 (ADR-24,
 * {@code switch-a-client-application-to-a-new-model-version-through-the-gateway}).
 */
@SemanticGraphTest(schema = "money_trail_switch")
class MoneyTrailReleaseSwitchIT {
    private static final int WRITES = 200;

    @Test
    void switchesToReleaseTwoWhileClientsOfReleaseOneKeepWriting(final TestSchema shared) throws Exception {
        // A schema of its own: the class's schema may be at release 2 already.
        final TestSchema schema = shared.environment().isolated("money_trail_switch");
        SemanticGraphMigrations.apply(schema.dataSource(), Optional.of(schema.schema()),
                MoneyTrailReleaseSwitchIT.class.getClassLoader(), Optional.of("1"));
        final SemanticModel releaseOne = releaseOne();
        final AtomicInteger written = new AtomicInteger();
        final ExecutorService clients = Executors.newFixedThreadPool(2);
        try {
            final List<Future<Integer>> writing = List.of(
                    clients.submit(() -> write(schema, releaseOne, "Account", "R1-A-", written)),
                    clients.submit(() -> write(schema, releaseOne, "Customer", "r1-c-", written)));
            await("the first writes of release 1").atMost(Duration.ofSeconds(30)).until(() -> written.get() >= 20);

            final MoneyTrailBank bank = new MoneyTrailBank(schema);
            // Releases 2 and 3: release 3 only adds the version guards of schema generation 4.
            assertThat(bank.open()).as("the migrations of releases 2 and 3").isEqualTo(2);
            assertThat(written.get()).as("the writes of release 1 when the migration ended").isLessThan(2 * WRITES);
            bank.open("MT-01", 1000);
            bank.open("MT-02", 0);
            bank.send(bank.booking("MT-01", "MT-02", 300));

            for (final Future<Integer> writer : writing) {
                assertThat(writer.get()).isEqualTo(WRITES);
            }
            final JdbcTemplate rows = new JdbcTemplate(schema.postgresqlDataSource());
            assertThat(rows.queryForObject("SELECT count(*) FROM account WHERE account_number LIKE 'R1-A-%'",
                    Integer.class)).isEqualTo(WRITES);
            assertThat(rows.queryForObject("SELECT count(*) FROM customer WHERE customer_id LIKE 'r1-c-%'",
                    Integer.class)).isEqualTo(WRITES);
            await("the booking's apply").atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                assertThat(bank.balance("MT-01")).isEqualByComparingTo(BigDecimal.valueOf(700));
                assertThat(bank.balance("MT-02")).isEqualByComparingTo(BigDecimal.valueOf(300));
            });
        } finally {
            clients.shutdownNow();
        }
    }

    @Test
    void aClientOfReleaseOneFollowsTheMoneyOnTheDatabaseOfReleaseTwo(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        bank.open();
        bank.owns("Anna", "A-1");
        bank.owns("Ben", "B-2");
        bank.paid("A-1", "B-2");
        bank.paid("A-1", "C-3");
        bank.paid("B-2", "D-4");

        final MoneyTrailBank releaseOne = new MoneyTrailBank(schema, releaseOne());
        assertThat(releaseOne.fromSql(MoneyTrailBank.receivedMoneyFrom("Anna"))).containsExactly("B-2", "C-3");
        assertThat(releaseOne.fromOpenCypher(MoneyTrailBank.receivedMoneyFrom("Anna"))).containsExactly("B-2", "C-3");
    }

    /** Writes the aggregates as a client of the release does, with the statements its model generates. */
    private static int write(final TestSchema schema, final SemanticModel model, final String concept,
            final String prefix, final AtomicInteger written) throws SQLException {
        final AggregateStatements statements = new PostgresqlDatabase().aggregateStatements(model, concept,
                Optional.of(schema.schema()));
        final DataSource dataSource = schema.postgresqlDataSource();
        for (int index = 0; index < WRITES; index++) {
            try (Connection connection = dataSource.getConnection();
                    PreparedStatement insert = connection.prepareStatement(statements.insert())) {
                int parameter = 1;
                for (final Column column : statements.columns()) {
                    final String value = switch (column.member()) {
                    case "accountNumber", "customerId" -> prefix + index;
                    case "kind" -> "personal";
                    case "fullName" -> "Customer " + index;
                    default -> null;
                    };
                    if (value == null) {
                        insert.setNull(parameter++, Types.NULL);
                    } else {
                        insert.setObject(parameter++, value, Types.OTHER);
                    }
                }
                insert.executeUpdate();
            }
            written.incrementAndGet();
        }
        return WRITES;
    }

    private static SemanticModel releaseOne() {
        try (InputStream in = MoneyTrailReleaseSwitchIT.class.getClassLoader()
                .getResourceAsStream("META-INF/semantic-graph/releases/model-1.0.json")) {
            return SemanticModelJson.read(JsonMapper.builder().build().readTree(in).get("model").toString());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}

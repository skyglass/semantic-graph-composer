package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * Behaviour of the pinned gateway that the library works around: each test asserts what the gateway should answer and
 * fails until it does. They are tagged {@code pending}, so the build leaves them out, and {@code gateway-finding}, so
 * they run on demand:
 * {@code ./mvnw verify -Psql-gateway-composer -pl semantic-graph-gateway-it -Dtest.excludeTags=none
 * -Dgroups=gateway-finding}. When one passes, the library drops its workaround and the test joins the gateway contract.
 */
@Tag("pending")
@Tag("gateway-finding")
@SemanticGraphTest(schema = "finding")
class GatewayFindingsIT {
    private static TestSchema schema;

    @BeforeAll
    static void createTheTable(final TestSchema created) throws SQLException {
        schema = created;
        try (Connection connection = schema.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + table() + " (id text PRIMARY KEY, label text)");
        }
    }

    @Test
    @DisplayName("GF-1, seen on gateway 0a4ef5e: an asynchronous transaction after a committed synchronous one on the"
            + " same session is acknowledged with W-SGC-96 and applied")
    void appliesAnAsynchronousTransactionAfterACommittedSynchronousOne() throws SQLException {
        final String id = UUID.randomUUID().toString();
        final List<String> warnings = new ArrayList<>();
        try (Connection connection = schema.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute("SELECT 1");
            connection.commit();
            statement.executeUpdate(WriteMarker.asynchronous(java.util.Optional.of("Finding:" + id + ":1"))
                    + "INSERT INTO " + table() + " (id, label) VALUES ('" + id + "', 'after-commit')");
            collect(statement.getWarnings(), warnings);
            connection.commit();
            collect(connection.getWarnings(), warnings);
        }
        // Expected, as after a rolled-back transaction or an autocommit statement: W-SGC-96, then the row applied.
        assertThat(warnings).anyMatch(warning -> warning.contains("W-SGC-96"));
        final JdbcTemplate rows = new JdbcTemplate(schema.dataSource());
        await("the apply of " + id).atMost(Duration.ofSeconds(30)).until(() -> rows.queryForObject(
                "SELECT count(*) FROM " + table() + " WHERE id = ?", Integer.class, id) == 1);
    }

    private static void collect(final SQLWarning first, final List<String> warnings) {
        for (SQLWarning warning = first; warning != null; warning = warning.getNextWarning()) {
            warnings.add(warning.getMessage());
        }
    }

    private static String table() {
        return schema.schema() + ".finding";
    }
}

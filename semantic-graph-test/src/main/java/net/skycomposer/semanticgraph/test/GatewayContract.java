package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

/**
 * What the library relies on from SQL Gateway Composer's PostgreSQL protocol (ADR-32): one test per rule, run against
 * {@link GatewayStandIn#answering()} on every build and against the real gateway in the integration tests, so a changed
 * answer of the gateway fails the contract, and the stand-in never answers what the gateway does not. A rule learned
 * from the gateway is added here, and so to both sides.
 */
public abstract class GatewayContract {
    /** @return the data source of the gateway's PostgreSQL protocol, or of its stand-in */
    protected abstract DataSource gateway();

    /** @return a table with the text columns {@code id} and {@code label} that the login may write */
    protected abstract String table();

    @Test
    void answersAnAsynchronousWriteWithoutARowCount() throws SQLException {
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            assertThat(statement.executeUpdate(GatewayStandIn.ASYNCHRONOUS + " " + insert("held"))).isZero();
            connection.rollback();
        }
    }

    @Test
    void warnsThatAnAsynchronousWriteIsAppliedLater() throws SQLException {
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(GatewayStandIn.ASYNCHRONOUS + " " + insert("warned"));
            final List<String> warnings = new ArrayList<>();
            for (SQLWarning warning = statement.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                warnings.add(warning.getMessage());
            }
            assertThat(warnings).anyMatch(warning -> warning.contains("W-SGC-96"));
        }
    }

    @Test
    void refusesASynchronousWriteAfterAnAsynchronousOneInTheSameTransaction() throws SQLException {
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.executeUpdate(GatewayStandIn.ASYNCHRONOUS + " " + insert("held"));
            assertThatThrownBy(() -> statement.executeUpdate(GatewayStandIn.SYNCHRONOUS + " " + insert("refused")))
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getSQLState())
                            .isEqualTo("25000"))
                    .hasMessageContaining("E-SGC-94");
            connection.rollback();
        }
    }

    @Test
    void refusesAnAsynchronousWriteThatIsNoPlainWrite() throws SQLException {
        // Only one INSERT of a VALUES list, UPDATE, DELETE, or MERGE without RETURNING goes to the write log; a graph
        // write through SELECT ... cypher(...) does not either (OI-13).
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            assertThatThrownBy(() -> statement.execute(GatewayStandIn.ASYNCHRONOUS + " INSERT INTO " + table()
                    + " (id, label) SELECT id || '-copy', label FROM " + table()))
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getSQLState())
                            .isEqualTo("0A000"))
                    .hasMessageContaining("E-SGC-93");
            connection.rollback();
        }
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void refusesADifferentTransactionUnderAUsedKeyAtCommitAndTakesTheSameOneAsAResend() throws SQLException {
        final String id = UUID.randomUUID().toString();
        final String key = "Contract:" + id + ":1";
        final String marker = "/* sgc: async key='" + key + "' */ ";
        final String insert = "INSERT INTO " + table() + " (id, label) VALUES ('" + id + "', 'first')";

        committed(marker + insert, GatewayStandIn.ASYNCHRONOUS + " UPDATE " + table() + " SET label = 'second' WHERE id = '"
                + id + "'");
        committed(marker + insert, GatewayStandIn.ASYNCHRONOUS + " UPDATE " + table() + " SET label = 'second' WHERE id = '"
                + id + "'");
        for (final String other : List.of(GatewayStandIn.ASYNCHRONOUS + " UPDATE " + table()
                + " SET label = 'other value' WHERE id = '" + id + "'", GatewayStandIn.ASYNCHRONOUS + " DELETE FROM "
                        + table() + " WHERE id = '" + id + "'")) {
            assertThatThrownBy(() -> committed(marker + insert, other)).as(other)
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getSQLState())
                            .isEqualTo("22023"))
                    .hasMessageContaining("E-SGC-131").hasMessageContaining(key);
        }
    }

    private void committed(final String first, final String second) throws SQLException {
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.executeUpdate(first);
                statement.executeUpdate(second);
            } catch (final SQLException refused) {
                connection.rollback();
                throw new AssertionError("refused at a statement, not at COMMIT: " + refused.getMessage(), refused);
            }
            connection.commit();
        }
    }

    @Test
    void answersASynchronousWriteWithItsRowCount() throws SQLException {
        try (Connection connection = gateway().getConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeUpdate(GatewayStandIn.SYNCHRONOUS + " " + insert("written"))).isOne();
        }
    }

    private String insert(final String label) {
        return "INSERT INTO " + table() + " (id, label) VALUES ('" + UUID.randomUUID() + "', '" + label + "')";
    }
}

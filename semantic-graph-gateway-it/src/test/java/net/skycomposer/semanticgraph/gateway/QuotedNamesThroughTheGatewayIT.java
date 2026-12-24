package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDialect;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * A name quoted by PostgreSQL's dialect reaches PostgreSQL through the gateway exactly as written, with its double
 * quote and its upper-case letters, and a plain lowercase name is the same name quoted or not (ADR-52).
 */
@SemanticGraphTest(schema = "quoted_names")
class QuotedNamesThroughTheGatewayIT {
    private static final PostgresqlDialect DIALECT = new PostgresqlDialect();

    @Test
    @DisplayName("a quoted name with a double quote and upper case is created exactly as written")
    void aQuotedNameIsCreatedExactlyAsWritten(final TestSchema schema) throws SQLException {
        final String name = "Order \"Lines\"";
        try (Connection connection = schema.dataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + DIALECT.quote(schema.schema()) + "." + DIALECT.quote(name)
                    + " (line_id integer PRIMARY KEY)");
            statement.execute("CREATE TABLE " + DIALECT.quote(schema.schema()) + "." + DIALECT.quote("plain_lines")
                    + " (line_id integer PRIMARY KEY)");
            // A plain lowercase name is the same unquoted: the quoting never changes what the database reads.
            statement.execute("INSERT INTO plain_lines (line_id) VALUES (1)");
        }
        try (Connection connection = schema.postgresqlDataSource().getConnection();
                PreparedStatement tables = connection.prepareStatement("SELECT c.relname FROM pg_class c JOIN "
                        + "pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = ? AND c.relkind = 'r' "
                        + "ORDER BY c.relname")) {
            tables.setString(1, schema.schema());
            try (ResultSet rows = tables.executeQuery()) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo(name);
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("plain_lines");
                assertThat(rows.next()).isFalse();
            }
        }
    }
}

package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * The SQL features of a client's analytical reports, each read through the gateway's JDBC driver before a report uses
 * it (print-the-banks-money-flow-reports-in-the-demo, N4): window sums, RANK, common table expressions,
 * percentile_cont, LAG, and a month taken in UTC whatever the session's time zone. A feature the gateway refuses or
 * answers differently from PostgreSQL is a gateway finding.
 */
@SemanticGraphTest(schema = "analytics")
class AnalyticalSqlThroughTheGatewayIT {
    private static TestSchema schema;
    private static JdbcTemplate rows;

    @BeforeAll
    static void createTheMovements(final TestSchema created) throws SQLException {
        schema = created;
        try (Connection connection = schema.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + table() + " (id integer PRIMARY KEY, owner text, amount numeric,"
                    + " booked_at timestamptz)");
            statement.execute("INSERT INTO " + table() + " VALUES"
                    + " (1, 'anna', 100, '2026-01-05T12:00:00Z'), (2, 'anna', 300, '2026-01-20T12:00:00Z'),"
                    + " (3, 'ben', 50, '2026-01-07T12:00:00Z'), (4, 'ben', 400, '2026-03-31T23:30:00Z')");
        }
        rows = new JdbcTemplate(schema.dataSource());
    }

    @Test
    @DisplayName("A window sum gives each owner's running total")
    void windowSum() {
        assertThat(rows.queryForList("SELECT SUM(amount) OVER (PARTITION BY owner ORDER BY booked_at) AS running FROM "
                + table() + " WHERE owner = 'anna' ORDER BY booked_at", Integer.class)).containsExactly(100, 400);
    }

    @Test
    @DisplayName("RANK gives equal amounts one rank")
    void rank() {
        assertThat(rows.queryForList("SELECT RANK() OVER (ORDER BY total DESC) FROM (SELECT owner, SUM(amount) AS total"
                + " FROM " + table() + " GROUP BY owner) totals ORDER BY 1", Integer.class)).containsExactly(1, 2);
    }

    @Test
    @DisplayName("A common table expression is read as a table")
    void commonTableExpression() {
        assertThat(rows.queryForObject("WITH totals AS (SELECT owner, SUM(amount) AS total FROM " + table()
                + " GROUP BY owner) SELECT total FROM totals WHERE owner = 'ben'", Integer.class)).isEqualTo(450);
    }

    @Test
    @DisplayName("percentile_cont gives the median")
    void percentileCont() {
        assertThat(rows.queryForObject("SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY amount) FROM " + table(),
                Double.class)).isEqualTo(200.0);
    }

    @Test
    @DisplayName("LAG gives the previous booking's moment")
    void lag() {
        assertThat(rows.queryForObject("SELECT EXTRACT(EPOCH FROM booked_at - LAG(booked_at) OVER (ORDER BY booked_at))"
                + " / 86400 FROM " + table() + " WHERE owner = 'anna' ORDER BY booked_at DESC LIMIT 1", Double.class))
                .isEqualTo(15.0);
    }

    @Test
    @DisplayName("A month taken in UTC does not move with the session's time zone")
    void monthInUtcWhateverTheSessionsTimeZone() throws SQLException {
        try (Connection connection = schema.dataSource().getConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET TIME ZONE 'Asia/Tokyo'");
            }
            final JdbcTemplate tokyo = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            final List<Map<String, Object>> months = tokyo.queryForList("SELECT"
                    + " CAST(EXTRACT(MONTH FROM timezone('UTC', booked_at)) AS INTEGER) AS in_utc,"
                    + " CAST(EXTRACT(MONTH FROM booked_at) AS INTEGER) AS in_session FROM " + table() + " WHERE id = 4");
            assertThat(months).singleElement().satisfies(month -> {
                assertThat(month.get("in_utc")).isEqualTo(3);
                // Proves the session's time zone took effect, so the UTC month is a real difference.
                assertThat(month.get("in_session")).isEqualTo(4);
            });
        }
    }

    private static String table() {
        return schema.schema() + ".movement";
    }
}

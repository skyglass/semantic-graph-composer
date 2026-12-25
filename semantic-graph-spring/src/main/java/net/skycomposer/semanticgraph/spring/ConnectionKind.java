package net.skycomposer.semanticgraph.spring;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Which connection a data source reaches: SQL Gateway Composer, or the database itself through its own driver (ADR-53).
 * A {@code jdbc:sgc:} URL is the gateway; on another URL one probe tells them apart: the gateway's own command
 * {@value #PROBE}, which the database refuses as a syntax error ({@value #SYNTAX_ERROR}) and the gateway answers.
 */
public enum ConnectionKind {
    /** SQL Gateway Composer, through its own driver or its PostgreSQL protocol. */
    GATEWAY,
    /** The database itself, through its own driver. */
    DATABASE;

    /** The probe: a command only the gateway knows. */
    static final String PROBE = "SHOW GATEWAY SCHEMAS";
    /** The SQLSTATE of a syntax error, which the database answers the probe with. */
    static final String SYNTAX_ERROR = "42601";

    /** @return its name in the setting {@code semantic-graph.connection} */
    public String setting() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * @param dataSource the data source
     * @return the connection it reaches, told by its URL or by one probe
     */
    // [impl -> dsn~the-databases-own-driver-as-a-second-connection~1]
    public static ConnectionKind of(final DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            final String url = connection.getMetaData().getURL();
            if (url != null && url.startsWith(SemanticGraphHibernateProperties.SGC_JDBC_PREFIX)) {
                return GATEWAY;
            }
            return probe(connection);
        } catch (final SQLException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-30", "The repositories cannot tell which "
                    + "connection their data source reaches: it gives no connection (SQLSTATE "
                    + exception.getSQLState() + ").", "Check the data source's JDBC URL, login, and network, and "
                            + "start the application again once it connects."), exception);
        }
    }

    /**
     * @param dataSource the data source
     * @param configured the configured connection, {@code gateway} or {@code database}; blank to take the probe's
     * @return the connection it reaches, when it is the configured one
     */
    // [impl -> dsn~the-databases-own-driver-as-a-second-connection~1]
    public static ConnectionKind of(final DataSource dataSource, final String configured) {
        final String setting = configured == null ? "" : configured.strip();
        if (!setting.isEmpty() && !GATEWAY.setting().equals(setting) && !DATABASE.setting().equals(setting)) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-29", "The setting semantic-graph.connection "
                    + "is \"" + setting + "\", which is no connection.", "Set it to gateway or database, or leave it "
                            + "out to let the library tell the connection at start."));
        }
        final ConnectionKind reached = of(dataSource);
        if (!setting.isEmpty() && !reached.setting().equals(setting)) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-28", "The setting semantic-graph.connection is "
                    + "\"" + setting + "\", but the data source reaches the " + reached.setting() + ".", "Point the "
                            + "JDBC URL at the " + setting + ", or set semantic-graph.connection to "
                            + reached.setting() + " (or leave it out)."));
        }
        return reached;
    }

    private static ConnectionKind probe(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(PROBE);
            return GATEWAY;
        } catch (final SQLException refused) {
            if (!connection.getAutoCommit()) {
                // The refusal aborted the transaction the connection was in; it held nothing of the application's.
                connection.rollback();
            }
            // The gateway may refuse its own command to a login, with another SQLSTATE: it is still the gateway.
            return SYNTAX_ERROR.equals(refused.getSQLState()) ? DATABASE : GATEWAY;
        }
    }
}

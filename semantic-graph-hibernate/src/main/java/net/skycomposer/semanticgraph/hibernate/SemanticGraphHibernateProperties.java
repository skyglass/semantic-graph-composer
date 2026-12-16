package net.skycomposer.semanticgraph.hibernate;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.hibernate.cfg.AvailableSettings;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * The Hibernate settings of an application that reaches its database through SQL Gateway Composer (ADR-10): the
 * dialect of the database behind an {@code sgc-jdbc} URL, and the statement inspector that marks asynchronous writes.
 * A setting the application gives itself always wins.
 */
public final class SemanticGraphHibernateProperties {
    /** The URL prefix of the gateway's own JDBC driver, {@code sgc-jdbc}. */
    public static final String SGC_JDBC_PREFIX = "jdbc:sgc:";
    /** The Hibernate dialect of PostgreSQL. */
    public static final String POSTGRESQL_DIALECT = "org.hibernate.dialect.PostgreSQLDialect";

    private static final Logger LOG = System.getLogger(SemanticGraphHibernateProperties.class.getName());

    private SemanticGraphHibernateProperties() {
    }

    /**
     * @param jdbcUrl the data source's URL
     * @return the Hibernate dialect of the database behind the gateway, for an {@code sgc-jdbc} URL whose
     *         {@code provider} is PostgreSQL or not given; empty for any other URL
     */
    // [impl -> dsn~postgresql-dialect-for-sgc-jdbc-urls~1]
    public static Optional<String> dialectFor(final String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.regionMatches(true, 0, SGC_JDBC_PREFIX, 0, SGC_JDBC_PREFIX.length())) {
            return Optional.empty();
        }
        final int query = jdbcUrl.indexOf('?');
        String provider = "postgresql";
        if (query >= 0) {
            for (final String option : jdbcUrl.substring(query + 1).split("&")) {
                final int equals = option.indexOf('=');
                if (equals > 0 && option.substring(0, equals).equalsIgnoreCase("provider")) {
                    provider = option.substring(equals + 1).toLowerCase(Locale.ROOT);
                }
            }
        }
        return "postgresql".equals(provider) ? Optional.of(POSTGRESQL_DIALECT) : Optional.empty();
    }

    /**
     * @param jdbcUrl the data source's URL
     * @param model   the semantic model of the application
     * @return the warnings of the configuration: aggregates with asynchronous writes behind an {@code sgc-jdbc} URL,
     *         whose markers SQL Gateway Composer reads only on its PostgreSQL protocol for now (OI-12)
     */
    // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    public static List<String> warnings(final String jdbcUrl, final SemanticModel model) {
        final List<String> asynchronous = model.concepts().stream().filter(Concept::asynchronousWrites)
                .map(Concept::name).toList();
        if (asynchronous.isEmpty() || jdbcUrl == null
                || !jdbcUrl.regionMatches(true, 0, SGC_JDBC_PREFIX, 0, SGC_JDBC_PREFIX.length())) {
            return List.of();
        }
        return List.of(ErrorMessage.of("W-SGR-HIB-1", "The aggregates " + asynchronous + " have asynchronous writes,"
                + " but SQL Gateway Composer reads the write markers only on its PostgreSQL protocol, not on the"
                + " WebSocket protocol of sgc-jdbc, so their writes run synchronously.",
                "Connect with PostgreSQL's driver to the gateway's PostgreSQL port"
                        + " (jdbc:postgresql://<gateway>:5432/<database>) to write them asynchronously."));
    }

    /**
     * Adds the settings the application has not given itself.
     *
     * @param properties the Hibernate settings, changed in place
     * @param jdbcUrl    the data source's URL
     * @param model      the semantic model of the application
     */
    public static void apply(final Map<String, Object> properties, final String jdbcUrl, final SemanticModel model) {
        dialectFor(jdbcUrl).ifPresent(dialect -> properties.putIfAbsent(AvailableSettings.DIALECT, dialect));
        warnings(jdbcUrl, model).forEach(warning -> LOG.log(Level.WARNING, warning));
        if (model.concepts().stream().anyMatch(Concept::asynchronousWrites)) {
            properties.putIfAbsent(AvailableSettings.STATEMENT_INSPECTOR, new SemanticGraphStatementInspector(model));
        }
    }
}

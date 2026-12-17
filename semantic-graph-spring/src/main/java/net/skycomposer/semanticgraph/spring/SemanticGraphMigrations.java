package net.skycomposer.semanticgraph.spring;

import java.util.Optional;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.output.MigrateResult;

/**
 * Applies the migrations the build generated from the semantic model ({@code db/migration/semanticgraph}) with Flyway,
 * through the application's data source, so through the gateway. They keep a history table of their own, so their
 * versions never meet the application's own migrations (ADR-23); they run after the application's migrations, on a
 * schema that may already hold the application's tables.
 */
public final class SemanticGraphMigrations {
    /** The Flyway location of the generated migrations. */
    public static final String LOCATION = "classpath:db/migration/semanticgraph";
    /** The Flyway history table of the generated migrations. */
    public static final String HISTORY_TABLE = "semantic_graph_schema_history";

    private SemanticGraphMigrations() {
    }

    /**
     * Applies the migrations that the database does not have yet; applying them again changes nothing.
     *
     * @param dataSource  the application's data source
     * @param schema      the schema of the tables; the connection's search path when empty
     * @param classLoader the class loader that finds the migrations
     * @return what Flyway applied
     */
    public static MigrateResult apply(final DataSource dataSource, final Optional<String> schema,
            final ClassLoader classLoader) {
        return apply(dataSource, schema, classLoader, Optional.empty());
    }

    /**
     * Applies the migrations that the database does not have yet, up to a version.
     *
     * @param dataSource  the application's data source
     * @param schema      the schema of the tables; the connection's search path when empty
     * @param classLoader the class loader that finds the migrations
     * @param target      the last Flyway version to apply, such as {@code 2}; every migration when empty
     * @return what Flyway applied
     */
    public static MigrateResult apply(final DataSource dataSource, final Optional<String> schema,
            final ClassLoader classLoader, final Optional<String> target) {
        final FluentConfiguration configuration = Flyway.configure(classLoader).dataSource(dataSource)
                .locations(LOCATION).table(HISTORY_TABLE).baselineOnMigrate(true).baselineVersion("0")
                .failOnMissingLocations(false);
        schema.ifPresent(configuration::schemas);
        target.ifPresent(configuration::target);
        return configuration.load().migrate();
    }
}

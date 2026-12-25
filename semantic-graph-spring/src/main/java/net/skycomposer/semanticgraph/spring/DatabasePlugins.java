package net.skycomposer.semanticgraph.spring;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabases;

/** The choice of the database's plugin at an application's start (ADR-33). */
public final class DatabasePlugins {
    private DatabasePlugins() {
    }

    /**
     * @param loader     the application's class loader
     * @param configured {@code semantic-graph.database}; blank when it is not set
     * @param dataSource the application's data source, asked for its database only when several plugins are found
     * @return the plugin of its class path that generates its database's SQL
     */
    public static SqlDatabase choose(final ClassLoader loader, final String configured,
            final Optional<DataSource> dataSource) {
        return choose(SqlDatabases.onTheClassPath(loader), configured, dataSource, builtFor(loader));
    }

    /**
     * @param plugins    the plugins on the class path
     * @param configured {@code semantic-graph.database}; blank when it is not set
     * @param dataSource the application's data source, asked for its database only when several plugins are found
     * @param builtFor   the database the migrations were generated for, as the build recorded it
     * @return the chosen plugin
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public static SqlDatabase choose(final List<SqlDatabase> plugins, final String configured,
            final Optional<DataSource> dataSource, final Optional<String> builtFor) {
        final SqlDatabase chosen = SqlDatabases.choose(plugins, configured, () -> dataSource.flatMap(
                DatabasePlugins::reported));
        builtFor.filter(built -> !built.equalsIgnoreCase(chosen.product())).ifPresent(built -> {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-31", "The migrations were generated for "
                    + built + ", and the application starts on " + chosen.product() + ".", "Generate the "
                            + "migrations for the database the application uses (the migration goal's parameter "
                            + "database), or set semantic-graph.database to the database they were generated for."));
        });
        return chosen;
    }

    /** @return the database the build recorded for the migrations of the class path; empty when it recorded none */
    static Optional<String> builtFor(final ClassLoader loader) {
        try (InputStream recorded = loader.getResourceAsStream(SqlDatabases.BUILT_FOR)) {
            return recorded == null ? Optional.empty()
                    : Optional.of(new String(recorded.readAllBytes(), StandardCharsets.UTF_8).strip())
                            .filter(product -> !product.isEmpty());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Optional<String> reported(final DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            return Optional.ofNullable(connection.getMetaData().getDatabaseProductName());
        } catch (final SQLException exception) {
            return Optional.empty();
        }
    }
}

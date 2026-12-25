package net.skycomposer.semanticgraph.sql.spi;

import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.Supplier;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/** The plugins that generate the SQL of a database, found on a class path, and the choice of one (ADR-33). */
public final class SqlDatabases {
    /** The resource in which the build records the database the migrations were generated for. */
    public static final String BUILT_FOR = "META-INF/semantic-graph/releases/database";

    private SqlDatabases() {
    }

    /**
     * @param loader the class loader of the application or the build
     * @return the plugins it has, in the order of the class path
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public static List<SqlDatabase> onTheClassPath(final ClassLoader loader) {
        return ServiceLoader.load(SqlDatabase.class, loader).stream().map(ServiceLoader.Provider::get).toList();
    }

    /**
     * Chooses the plugin of the configured database; without one, the only plugin found; with several, the plugin of
     * the database the connection reports.
     *
     * @param plugins    the plugins found
     * @param configured the configured database product; blank when none is configured
     * @param reported   the product the connection reports, asked only when several plugins are found and none is
     *                   configured; empty when it cannot tell
     * @return the chosen plugin
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public static SqlDatabase choose(final List<SqlDatabase> plugins, final String configured,
            final Supplier<Optional<String>> reported) {
        final String setting = configured == null ? "" : configured.strip();
        final String product;
        if (!setting.isEmpty()) {
            product = setting;
        } else if (plugins.stream().map(plugin -> plugin.product().toLowerCase(java.util.Locale.ROOT)).distinct()
                .count() == 1) {
            // One database: its plugin, or its plugins, which the check below refuses as two.
            product = plugins.getFirst().product();
        } else {
            product = reported.get().orElse("");
        }
        final List<SqlDatabase> matching = plugins.stream().filter(plugin -> plugin.product().equalsIgnoreCase(
                product)).toList();
        if (matching.isEmpty()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SQL-11", "No plugin on the class path generates "
                    + "the SQL of " + (product.isEmpty() ? "the database the connection reaches" : product)
                    + "; the class path has the plugins of " + plugins.stream().map(SqlDatabase::product).toList()
                    + ".", "Add the plugin of the database as a dependency of the application and of "
                            + "semantic-graph-maven-plugin, or set semantic-graph.database to the database of a plugin "
                            + "on the class path."));
        }
        if (matching.size() > 1) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SQL-12", "The class path has the plugins "
                    + matching.stream().map(plugin -> plugin.getClass().getName()).toList() + " for the database "
                    + product + ", so the library cannot choose one.", "Keep one plugin of the database on the "
                            + "class path: remove the other dependency."));
        }
        final SqlDatabase chosen = matching.getFirst();
        if (chosen.spiVersion() != SqlDatabase.SPI_VERSION) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SQL-10", "The plugin "
                    + chosen.getClass().getName() + " of " + chosen.product() + " was built against version "
                    + chosen.spiVersion() + " of semantic-graph-sql-spi, and this library has version "
                    + SqlDatabase.SPI_VERSION + ".", "Use a release of the plugin built for this library's "
                            + "semantic-graph-sql-spi, or the library's release the plugin was built for."));
        }
        return chosen;
    }
}

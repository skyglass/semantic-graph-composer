package net.skycomposer.semanticgraph.spring;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import org.flywaydb.core.api.MigrationInfo;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.output.MigrateResult;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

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
     * Leaves a separate application login only inserts and reads of every table of an append-only aggregate, once the
     * migration login, which owns the tables, applied the migrations (ADR-43); the triggers refuse the changes of every
     * login, the grants add the database's own refusal of the application's login. Running it again changes nothing.
     *
     * @param migrationLogin   the data source of the migration login ({@code spring.flyway.user})
     * @param applicationLogin the application's login ({@code spring.datasource.username})
     * @param model            the semantic model
     * @param database         the module of the database
     * @param schema           the schema of the tables; the connection's search path when empty
     * @return the statements run; none when the logins are the same
     * @throws SemanticGraphException {@code E-SGR-SPR-21} when the database refuses a grant
     */
    // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    public static List<String> grantAppendOnly(final DataSource migrationLogin, final String applicationLogin,
            final SemanticModel model, final SqlDatabase database, final Optional<String> schema) {
        final JdbcTemplate jdbc = new JdbcTemplate(migrationLogin);
        try {
            if (applicationLogin.equals(jdbc.queryForObject("SELECT current_user", String.class))) {
                return List.of();
            }
            final List<String> statements = database.appendOnlyGrants(model, schema, applicationLogin);
            statements.forEach(jdbc::execute);
            return statements;
        } catch (final DataAccessException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-21", "Leaving the login " + applicationLogin
                    + " only inserts and reads of the append-only aggregates failed: " + exception.getMessage() + ".",
                    "Let the migration login (spring.flyway.user) own the tables of the semantic model, as it does when "
                            + "its migrations create them, and give the application's login USAGE on their schema."),
                    exception);
        }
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
        final Flyway flyway = configuration.load();
        final List<String> known = new ArrayList<>();
        final List<String> ahead = new ArrayList<>();
        for (final MigrationInfo migration : flyway.info().all()) {
            if (migration.getVersion() == null) {
                continue;
            }
            (migration.getState().name().startsWith("FUTURE") ? ahead : known).add(migration.getVersion().getVersion());
        }
        refuseADatabaseTooFarAhead(schema.orElse("of the connection"), known, ahead);
        return flyway.migrate();
    }

    /**
     * A client starts against a database of its own release or the next one, an old instance during a rollout, and
     * refuses one two or more releases ahead (ADR-24): their migrations may have dropped what it still uses.
     *
     * @param schema the schema of the tables
     * @param known  the releases the client has migrations for
     * @param ahead  the releases the database has and the client does not know
     * @throws SemanticGraphException {@code E-SGR-SPR-6} when the database is two or more releases ahead
     */
    // [impl -> dsn~every-model-version-switches-without-a-pause~1]
    static void refuseADatabaseTooFarAhead(final String schema, final List<String> known, final List<String> ahead) {
        if (ahead.size() >= 2) {
            final String client = known.isEmpty() ? "none" : known.get(known.size() - 1);
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-6", "The database of the schema " + schema
                    + " is at release " + ahead.get(ahead.size() - 1) + ", " + ahead.size()
                    + " releases ahead of this client's release " + client + ", whose statements may name what they"
                    + " removed.", "Deploy a client of release " + ahead.get(ahead.size() - 2) + " or later."));
        }
    }
}

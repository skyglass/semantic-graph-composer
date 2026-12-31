package net.skycomposer.semanticgraph.spring;

import org.springframework.dao.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Types;
import java.util.List;
import java.util.Map;

import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.QueryLanguages;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.sql.spi.GraphSqlQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;

/**
 * Runs semantic queries and the generated schemas through the application's data source, which reaches the database
 * through SQL Gateway Composer.
 */
public class SemanticGraphTemplate {
    private final JdbcTemplate jdbc;
    private final SemanticGraphTranslator translator;
    private final QueryLimits limits;

    /**
     * @param jdbc       the JDBC template of the application's data source
     * @param translator the translator of the semantic model
     */
    public SemanticGraphTemplate(final JdbcTemplate jdbc, final SemanticGraphTranslator translator) {
        this(jdbc, translator, QueryLimits.DEFAULTS);
    }

    /**
     * @param jdbc       the JDBC template of the application's data source
     * @param translator the translator of the semantic model
     * @param limits     the limits of a semantic query
     */
    // [impl -> dsn~every-statement-through-sql-gateway-composer~1]
    public SemanticGraphTemplate(final JdbcTemplate jdbc, final SemanticGraphTranslator translator,
            final QueryLimits limits) {
        this.jdbc = jdbc;
        this.translator = translator;
        this.limits = limits;
    }

    /**
     * @param query a semantic query
     * @return its rows from the relational schema, each keyed by attribute name
     * @throws SemanticGraphException {@code E-SGR-SPR-33} when a path's maximum passes the limit, {@code E-SGR-SPR-34}
     *                                when the answer has more rows than the limit, {@code E-SGR-SPR-35} when a query
     *                                with a path runs past the statement timeout
     */
    // [impl -> dsn~one-semantic-query-two-translations~1]
    public List<Map<String, Object>> query(final SemanticQuery query) {
        boolean path = false;
        for (final SemanticQuery.Step step : query.steps()) {
            final PathLength length = step.length();
            if (length != null && length.maximum() != null && length.maximum() > this.limits.maxPathLength()) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-33", "The query follows " + step.relation()
                        + " up to " + length.maximum() + " steps, more than the limit of " + this.limits.maxPathLength()
                        + ".", "Give a maximum of at most " + this.limits.maxPathLength() + ", none to follow it any"
                                + " number of steps within the statement timeout, or raise"
                                + " semantic-graph.query.max-path-length."));
            }
            path |= step.relation() != null && (length == null || !length.isOne());
        }
        final SqlQuery sql = this.translator.toSql(query);
        final int timeout = path ? (int) Math.max(1, this.limits.statementTimeout().toSeconds()) : 0;
        final List<Map<String, Object>> rows;
        try {
            rows = this.jdbc.query(connection -> {
                final PreparedStatement statement = connection.prepareStatement(sql.statement());
                for (int i = 0; i < sql.parameters().size(); i++) {
                    statement.setObject(i + 1, sql.parameters().get(i));
                }
                statement.setMaxRows(this.limits.maxRows() + 1);
                statement.setQueryTimeout(timeout);
                return statement;
            }, new ColumnMapRowMapper());
        } catch (final QueryTimeoutException timedOut) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-35", "The query ran past the statement timeout"
                    + " of " + this.limits.statementTimeout() + ".", "Narrow it with a filter or a maximum number of"
                            + " steps, or raise semantic-graph.query.statement-timeout."), timedOut);
        }
        if (rows.size() > this.limits.maxRows()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-34", "The query answers more than the limit of "
                    + this.limits.maxRows() + " rows.", "Narrow it with a filter or a maximum number of steps, or raise"
                            + " semantic-graph.query.max-rows."));
        }
        return rows;
    }

    /**
     * Asks a question in a query language on the class path, such as the subset of openCypher of
     * {@code semantic-graph-opencypher}: the language parses it into a semantic query, which runs as {@link #query}
     * does, under the same limits (ADR-42, ADR-57).
     *
     * @param language   the language's name, such as {@code openCypher}
     * @param text       the question
     * @param parameters the values of its named parameters
     * @return its rows, each keyed by attribute name
     */
    // [impl -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    public List<Map<String, Object>> query(final String language, final String text, final Map<String, ?> parameters) {
        return query(QueryLanguages.named(language, Thread.currentThread().getContextClassLoader())
                .parse(this.translator.model(), text, parameters));
    }

    /**
     * @param query a semantic query
     * @return its rows from the property graph, each keyed by attribute name, with Apache AGE's {@code agtype} values;
     *         the query's values are bound as one parameter map without a type, so PostgreSQL gives it AGE's type
     *         {@code agtype} (RI-6)
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public List<Map<String, Object>> queryGraph(final SemanticQuery query) {
        final GraphSqlQuery age = this.translator.toGraphSql(query);
        return age.parameters().isEmpty() ? this.jdbc.queryForList(age.sql())
                : this.jdbc.queryForList(age.sql(), new SqlParameterValue(Types.OTHER, age.parameters().get()));
    }

    /**
     * Runs a native analytical query of the application, {@code semanticgraph/queries/<name>.sql} on the class path,
     * which the build checked against the semantic model; every value is bound to its named parameter, never written
     * into the SQL (ADR-33).
     *
     * @param name       the query's name
     * @param parameters the values of its named parameters, such as {@code account} for {@code :account}
     * @return its rows, each keyed by column
     * @throws SemanticGraphException {@code E-SGR-SPR-1} when the class path has no query of that name
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public List<Map<String, Object>> nativeQuery(final String name, final Map<String, ?> parameters) {
        return new NamedParameterJdbcTemplate(this.jdbc).queryForList(nativeSql(name), parameters);
    }

    private static String nativeSql(final String name) {
        final String resource = "semanticgraph/queries/" + name + ".sql";
        final ClassLoader context = Thread.currentThread().getContextClassLoader();
        try (InputStream in = (context == null ? SemanticGraphTemplate.class.getClassLoader() : context)
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-1", "The class path has no native query "
                        + name + " (" + resource + ").", "Put the query into src/main/resources/" + resource
                                + ", where the build checks it against the semantic model."));
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Creates the relational schema of the semantic model; statements that already took effect change nothing. */
    public void createRelationalSchema() {
        this.translator.relationalSchema().forEach(this.jdbc::execute);
    }

    /**
     * Creates the property graph of the semantic model in Apache AGE, which the database must have loaded; statements
     * that already took effect change nothing.
     *
     * @throws SemanticGraphException {@code E-SGR-SPR-32} when the database has no Apache AGE
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public void createGraphSchema() {
        try {
            this.translator.graphSchema().forEach(this.jdbc::execute);
        } catch (final DataAccessException failure) {
            if (withoutApacheAge(failure)) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-32", "The database has no Apache AGE, so the"
                        + " property graph cannot be created: " + failure.getMostSpecificCause().getMessage(), "Install "
                        + "Apache AGE on the database server, run CREATE EXTENSION age in the database, and load it with "
                        + "shared_preload_libraries or session_preload_libraries = 'age'."), failure);
            }
            throw failure;
        }
    }

    /** SQL states of a database without AGE: no schema ag_catalog, no function of it, no library file. */
    private static final java.util.Set<String> WITHOUT_AGE = java.util.Set.of("3F000", "42883", "58P01");

    private static boolean withoutApacheAge(final DataAccessException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof final java.sql.SQLException sql && WITHOUT_AGE.contains(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /** @return the translator of the semantic model */
    public SemanticGraphTranslator translator() {
        return this.translator;
    }
}

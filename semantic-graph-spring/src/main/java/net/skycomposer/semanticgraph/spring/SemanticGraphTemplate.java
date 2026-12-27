package net.skycomposer.semanticgraph.spring;

import org.springframework.dao.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Types;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import net.skycomposer.semanticgraph.model.ErrorMessage;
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

    /**
     * @param jdbc       the JDBC template of the application's data source
     * @param translator the translator of the semantic model
     */
    // [impl -> dsn~every-statement-through-sql-gateway-composer~1]
    public SemanticGraphTemplate(final JdbcTemplate jdbc, final SemanticGraphTranslator translator) {
        this.jdbc = jdbc;
        this.translator = translator;
    }

    /**
     * @param query a semantic query
     * @return its rows from the relational schema, each keyed by attribute name
     */
    public List<Map<String, Object>> query(final SemanticQuery query) {
        final SqlQuery sql = this.translator.toSql(query);
        return this.jdbc.queryForList(sql.statement(), sql.parameters().toArray());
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

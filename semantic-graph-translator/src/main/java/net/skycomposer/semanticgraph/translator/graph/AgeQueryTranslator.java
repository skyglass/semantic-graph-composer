package net.skycomposer.semanticgraph.translator.graph;

import java.util.Optional;

import net.skycomposer.semanticgraph.translator.query.GraphQuery;
import net.skycomposer.semanticgraph.translator.sql.SqlDialect;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wraps an openCypher query in the SQL of Apache AGE (ADR-7), so that the graph is queried through SQL Gateway Composer
 * like any table: {@code SELECT * FROM ag_catalog.cypher('<graph>', $$ <cypher> $$, ?) AS (<column> agtype, ...)}, with
 * the parameters as one JSON map.
 */
public final class AgeQueryTranslator {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SqlDialect dialect;
    private final String graph;

    /**
     * @param dialect the SQL dialect of the literals and identifiers
     * @param graph   the name of the graph
     */
    public AgeQueryTranslator(final SqlDialect dialect, final String graph) {
        this.dialect = dialect;
        this.graph = graph;
    }

    /**
     * @param query an openCypher query
     * @return its SQL for Apache AGE
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public AgeQuery translate(final GraphQuery query) {
        if (query.cypher().contains("$$")) {
            throw new IllegalArgumentException("An openCypher query of the translator never contains $$.");
        }
        final String columns = String.join(", ", query.columns().stream()
                .map(column -> this.dialect.quote(column) + " ag_catalog.agtype").toList());
        final boolean parameterized = !query.parameters().isEmpty();
        return new AgeQuery("SELECT * FROM ag_catalog.cypher(" + this.dialect.literal(this.graph) + ", $$\n"
                + query.cypher() + "\n$$" + (parameterized ? ", ?" : "") + ") AS (" + columns + ")",
                parameterized ? Optional.of(JSON.writeValueAsString(query.parameters())) : Optional.empty());
    }
}

package net.skycomposer.semanticgraph.spring;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of the semantic graph composer, {@code semantic-graph.*}.
 *
 * @param schema     the schema of the generated tables; the connection's search path when empty
 * @param graph      the name of the property graph in Apache AGE
 * @param async      the settings of asynchronous writes, {@code semantic-graph.async.*}
 * @param connection the connection the data source must reach, {@code gateway} or {@code database}; empty to let the
 *                   library tell it at start; pass it to {@link SemanticGraphRepositories#connection(String)} (ADR-53)
 * @param database   the database whose plugin generates the SQL, such as {@code PostgreSQL}; empty to take the only
 *                   plugin on the class path, or the database the connection reports when there are several
 * @param query      the limits of a semantic query, {@code semantic-graph.query.*}
 */
@ConfigurationProperties("semantic-graph")
public record SemanticGraphProperties(String schema, String graph, Async async, String connection,
        String database, Query query) {
    /** Applies the defaults. */
    public SemanticGraphProperties {
        schema = schema == null ? "" : schema;
        graph = graph == null || graph.isBlank() ? "semantic_graph" : graph;
        async = async == null ? new Async(null) : async;
        connection = connection == null ? "" : connection;
        database = database == null ? "" : database;
        query = query == null ? new Query(null, null, null) : query;
    }

    /**
     * The limits of a semantic query.
     *
     * @param maxRows          the most rows a query may answer ({@code semantic-graph.query.max-rows}); 10,000 by default
     * @param maxPathLength    the largest maximum of a path ({@code semantic-graph.query.max-path-length}); 50 by default
     * @param statementTimeout how long a query with a path may run ({@code semantic-graph.query.statement-timeout});
     *                         30 s by default
     */
    public record Query(Integer maxRows, Integer maxPathLength, Duration statementTimeout) {
        /** @return the limits, with the defaults where none is set */
        public QueryLimits limits() {
            return new QueryLimits(this.maxRows == null ? QueryLimits.DEFAULTS.maxRows() : this.maxRows,
                    this.maxPathLength == null ? QueryLimits.DEFAULTS.maxPathLength() : this.maxPathLength,
                    this.statementTimeout == null ? QueryLimits.DEFAULTS.statementTimeout() : this.statementTimeout);
        }
    }

    /**
     * The settings of asynchronous writes.
     *
     * @param deadline how long the gateway may take to start applying an asynchronous transaction
     *                 ({@code semantic-graph.async.deadline}); 30 s by default; pass it to
     *                 {@link SemanticGraphRepositories#deadline(Duration)}
     */
    public record Async(Duration deadline) {
        /** Applies the default. */
        public Async {
            deadline = deadline == null ? SemanticGraphRepositories.DEFAULT_DEADLINE : deadline;
        }
    }
}

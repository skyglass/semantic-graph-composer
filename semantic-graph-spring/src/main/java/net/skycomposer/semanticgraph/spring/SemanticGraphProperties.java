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
 */
@ConfigurationProperties("semantic-graph")
public record SemanticGraphProperties(String schema, String graph, Async async, String connection,
        String database) {
    /** Applies the defaults. */
    public SemanticGraphProperties {
        schema = schema == null ? "" : schema;
        graph = graph == null || graph.isBlank() ? "semantic_graph" : graph;
        async = async == null ? new Async(null) : async;
        connection = connection == null ? "" : connection;
        database = database == null ? "" : database;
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

package net.skycomposer.semanticgraph.spring;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of the semantic graph composer, {@code semantic-graph.*}.
 *
 * @param schema the schema of the generated tables; the connection's search path when empty
 * @param graph  the name of the property graph in Apache AGE
 * @param async  the settings of asynchronous writes, {@code semantic-graph.async.*}
 */
@ConfigurationProperties("semantic-graph")
public record SemanticGraphProperties(String schema, String graph, Async async) {
    /** Applies the defaults. */
    public SemanticGraphProperties {
        schema = schema == null ? "" : schema;
        graph = graph == null || graph.isBlank() ? "semantic_graph" : graph;
        async = async == null ? new Async(null) : async;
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

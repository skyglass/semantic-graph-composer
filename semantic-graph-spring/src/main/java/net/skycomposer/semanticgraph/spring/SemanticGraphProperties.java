package net.skycomposer.semanticgraph.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of the semantic graph composer, {@code semantic-graph.*}.
 *
 * @param schema the schema of the generated tables; the connection's search path when empty
 * @param graph  the name of the property graph in Apache AGE
 */
@ConfigurationProperties("semantic-graph")
public record SemanticGraphProperties(String schema, String graph) {
    /** Applies the defaults. */
    public SemanticGraphProperties {
        schema = schema == null ? "" : schema;
        graph = graph == null || graph.isBlank() ? "semantic_graph" : graph;
    }
}

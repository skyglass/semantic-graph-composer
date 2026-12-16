package net.skycomposer.semanticgraph.translator.query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An openCypher query with its named parameters ({@code $p0}, {@code $p1}, ...) and the names of its result columns.
 *
 * @param cypher     the query
 * @param parameters the values of its parameters, by name
 * @param columns    the names of its result columns, in order
 */
public record GraphQuery(String cypher, Map<String, Object> parameters, List<String> columns) {
    /** Copies the parameters and columns. */
    public GraphQuery {
        parameters = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
        columns = List.copyOf(columns);
    }
}

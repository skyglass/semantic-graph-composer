package net.skycomposer.semanticgraph.translator.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.model.query.QueryPath;
import net.skycomposer.semanticgraph.model.query.GraphQuery;

/**
 * Translates a semantic query into openCypher over the property graph (ADR-8): the path is one pattern of vertex and edge
 * labels, a step of more than one a pattern of its length ({@code *1..}, {@code *1..3}), every filter a named parameter, and the
 * result columns are named after the selected attributes. Vertex properties carry the attributes' names.
 */
public final class CypherQueryTranslator {
    private final SemanticModel model;

    /** @param model the semantic model */
    public CypherQueryTranslator(final SemanticModel model) {
        this.model = model;
    }

    /**
     * @param query a semantic query
     * @return its openCypher with named parameters
     */
    // [impl -> dsn~one-semantic-query-two-translations~1]
    public GraphQuery translate(final SemanticQuery query) {
        final QueryPath path = QueryPath.resolve(this.model, query);
        final StringBuilder pattern = new StringBuilder();
        final List<String> conditions = new ArrayList<>();
        final Map<String, Object> parameters = new LinkedHashMap<>();
        for (int i = 0; i < path.steps().size(); i++) {
            final QueryPath.ResolvedStep step = path.steps().get(i);
            if (i > 0) {
                pattern.append("-[:").append(Names.edgeLabel(step.via()))
                        .append(step.length().isOne() ? "" : "*" + step.length()).append("]->");
            }
            pattern.append("(n").append(i).append(':').append(Names.vertexLabel(step.concept())).append(')');
            for (final QueryPath.ResolvedFilter filter : step.filters()) {
                final String parameter = "p" + parameters.size();
                conditions.add("n" + i + "." + filter.attribute().name() + " = $" + parameter);
                parameters.put(parameter, filter.value());
            }
        }
        final int last = path.steps().size() - 1;
        final List<String> returns = new ArrayList<>();
        final List<String> columns = new ArrayList<>();
        for (final Attribute attribute : path.selected()) {
            returns.add("n" + last + "." + attribute.name() + " AS " + attribute.name());
            columns.add(attribute.name());
        }
        return new GraphQuery("MATCH " + pattern + (conditions.isEmpty() ? "" : "\nWHERE "
                + String.join(" AND ", conditions)) + "\nRETURN DISTINCT " + String.join(", ", returns), parameters,
                columns);
    }
}

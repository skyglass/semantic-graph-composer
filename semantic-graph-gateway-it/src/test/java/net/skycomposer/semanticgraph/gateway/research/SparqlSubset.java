package net.skycomposer.semanticgraph.gateway.research;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.jena.graph.Node;
import org.apache.jena.query.Query;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.sparql.core.TriplePath;
import org.apache.jena.sparql.core.Var;
import org.apache.jena.sparql.path.P_Link;
import org.apache.jena.sparql.path.P_OneOrMore1;
import org.apache.jena.sparql.path.Path;
import org.apache.jena.sparql.syntax.Element;
import org.apache.jena.sparql.syntax.ElementGroup;
import org.apache.jena.sparql.syntax.ElementPathBlock;
import org.apache.jena.vocabulary.RDF;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * The read-only SPARQL subset: {@code SELECT DISTINCT} over one basic graph pattern of the ontology's own IRIs, with
 * {@code rdf:type} for the start, literal values of the start's attributes, relationships or one-or-more paths of one
 * relationship ({@code :paidTo+}), and the selected attributes of the last resource. Everything else is refused.
 */
final class SparqlSubset {
    private final PatternResolver resolver;
    private final String namespace;
    private final Set<String> relations;

    SparqlSubset(final PatternResolver resolver, final SemanticModel model) {
        this.resolver = resolver;
        this.namespace = model.namespace();
        this.relations = model.concepts().stream().flatMap(concept -> concept.relations().stream())
                .map(Relationship::name).collect(Collectors.toSet());
    }

    GraphPattern parse(final String sparql) {
        final Query query = QueryFactory.create(sparql);
        if (!query.isSelectType() || !query.isDistinct()) {
            throw new SubsetRefusal("The subset answers SELECT DISTINCT only.");
        }
        if (query.hasOrderBy() || query.hasLimit() || query.hasOffset() || query.hasGroupBy()
                || query.hasAggregators() || query.hasValues() || query.hasHaving()) {
            throw new SubsetRefusal("The subset answers no solution modifiers or aggregates.");
        }
        final List<TriplePath> triples = triples(query.getQueryPattern());
        final Map<String, String> types = new LinkedHashMap<>();
        final List<TriplePath> rest = new ArrayList<>();
        for (final TriplePath triple : triples) {
            if (triple.isTriple() && triple.getPredicate().equals(RDF.type.asNode())) {
                types.put(variable(triple.getSubject()), local(triple.getObject()));
            } else {
                rest.add(triple);
            }
        }
        final Map<String, Edge> edges = new LinkedHashMap<>();
        final Map<String, Map<String, Node>> values = new LinkedHashMap<>();
        for (final TriplePath triple : rest) {
            final String subject = variable(triple.getSubject());
            if (triple.isTriple()) {
                final String name = local(triple.getPredicate());
                if (this.relations.contains(name)) {
                    put(edges, subject, new Edge(name, variable(triple.getObject()), 1, 1));
                } else {
                    values.computeIfAbsent(subject, ignored -> new LinkedHashMap<>()).put(name, triple.getObject());
                }
            } else {
                put(edges, subject, path(triple.getPath(), variable(triple.getObject())));
            }
        }
        final String startVariable = types.keySet().stream()
                .filter(candidate -> edges.values().stream().noneMatch(edge -> edge.object().equals(candidate)))
                .findFirst().orElseThrow(() -> new SubsetRefusal("The pattern has no start with an rdf:type."));
        final Concept start = this.resolver.concept(types.get(startVariable));
        final Map<String, Object> filters = new LinkedHashMap<>();
        final Map<String, String> selections = new LinkedHashMap<>();
        collectValues(start, values.getOrDefault(startVariable, Map.of()), filters, selections, true);
        final List<GraphPattern.Step> steps = new ArrayList<>();
        Concept current = start;
        String variable = startVariable;
        while (edges.containsKey(variable)) {
            final Edge edge = edges.get(variable);
            final Relationship relation = this.resolver.relation(current, edge.relation());
            final Concept target = this.resolver.target(relation);
            if (types.containsKey(edge.object()) && !types.get(edge.object()).equals(target.name())) {
                throw new SubsetRefusal("?" + edge.object() + " is no " + types.get(edge.object()) + ".");
            }
            steps.add(new GraphPattern.Step(relation, target, edge.minimum(), edge.maximum()));
            current = target;
            variable = edge.object();
            selections.clear();
            collectValues(current, values.getOrDefault(variable, Map.of()), filters, selections, false);
        }
        if (edges.size() != steps.size()) {
            throw new SubsetRefusal("The subset answers one path from the start, without branches.");
        }
        final List<String> selected = new ArrayList<>();
        for (final Var projected : query.getProjectVars()) {
            final String attribute = selections.get(projected.getVarName());
            if (attribute == null) {
                throw new SubsetRefusal("?" + projected.getVarName() + " is no attribute of the last resource.");
            }
            selected.add(attribute);
        }
        return new GraphPattern(start, filters, steps, selected);
    }

    private void collectValues(final Concept concept, final Map<String, Node> found, final Map<String, Object> filters,
            final Map<String, String> selections, final boolean start) {
        found.forEach((attribute, object) -> {
            this.resolver.requireAttribute(concept, attribute);
            if (object.isVariable()) {
                selections.put(object.getName(), attribute);
            } else if (object.isLiteral() && start) {
                filters.put(attribute, object.getLiteralValue());
            } else {
                throw new SubsetRefusal("The subset filters only the start, by literal values.");
            }
        });
    }

    private static void put(final Map<String, Edge> edges, final String subject, final Edge edge) {
        if (edges.put(subject, edge) != null) {
            throw new SubsetRefusal("?" + subject + " has two relationships: the subset answers one path.");
        }
    }

    private Edge path(final Path path, final String object) {
        if (path instanceof P_OneOrMore1 more && more.getSubPath() instanceof P_Link link) {
            return new Edge(local(link.getNode()), object, 1, null);
        }
        throw new SubsetRefusal("The subset answers one-or-more paths of one relationship, not " + path + ".");
    }

    private static List<TriplePath> triples(final Element pattern) {
        if (!(pattern instanceof ElementGroup group) || group.getElements().size() != 1
                || !(group.getElements().getFirst() instanceof ElementPathBlock block)) {
            throw new SubsetRefusal("The subset answers one basic graph pattern, without OPTIONAL, FILTER, UNION,"
                    + " MINUS, BIND, SERVICE, or subqueries.");
        }
        return block.getPattern().getList();
    }

    private static String variable(final Node node) {
        if (!node.isVariable()) {
            throw new SubsetRefusal("The subset names resources by variables, not " + node + ".");
        }
        return node.getName();
    }

    private String local(final Node node) {
        if (!node.isURI() || !node.getURI().startsWith(this.namespace)) {
            throw new SubsetRefusal("The subset uses the ontology's own IRIs (" + this.namespace + "), not " + node
                    + ".");
        }
        return node.getURI().substring(this.namespace.length());
    }

    private record Edge(String relation, String object, int minimum, Integer maximum) {
    }
}

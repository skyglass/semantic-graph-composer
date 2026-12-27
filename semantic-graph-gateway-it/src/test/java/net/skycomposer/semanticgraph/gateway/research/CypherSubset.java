package net.skycomposer.semanticgraph.gateway.research;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.neo4j.cypherdsl.core.KeyValueMapEntry;
import org.neo4j.cypherdsl.core.Match;
import org.neo4j.cypherdsl.core.Node;
import org.neo4j.cypherdsl.core.NodeLabel;
import org.neo4j.cypherdsl.core.Parameter;
import org.neo4j.cypherdsl.core.Relationship;
import org.neo4j.cypherdsl.core.SymbolicName;
import org.neo4j.cypherdsl.core.ast.Visitable;
import org.neo4j.cypherdsl.core.ast.Visitor;
import org.neo4j.cypherdsl.core.internal.RelationshipLength;
import org.neo4j.cypherdsl.parser.CypherParser;

import net.skycomposer.semanticgraph.model.Concept;

/**
 * The read-only openCypher subset: one {@code MATCH} of labelled nodes with inline maps of parameters, relationships to
 * the right with one type and an optional length, and {@code RETURN DISTINCT} of the last node's properties. Every other
 * element of the syntax tree is refused by its name.
 */
final class CypherSubset {
    private static final Set<String> ALLOWED = Set.of("ClausesBasedStatement", "Match", "Pattern",
            "RelationshipChain", "InternalRelationshipImpl", "InternalNodeImpl", "SymbolicName", "NodeLabel",
            "Properties", "MapExpression", "KeyValueMapEntry", "Parameter", "Details", "RelationshipTypes",
            "RelationshipLength", "Return", "Distinct", "ReturnBody", "ExpressionList", "InternalPropertyImpl",
            "PropertyLookup");

    private final PatternResolver resolver;

    CypherSubset(final PatternResolver resolver) {
        this.resolver = resolver;
    }

    GraphPattern parse(final String cypher, final Map<String, Object> parameters) {
        final Collector collector = new Collector();
        CypherParser.parse(cypher).accept(collector);
        if (collector.matches != 1) {
            throw new SubsetRefusal("The subset answers exactly one MATCH, not " + collector.matches + ".");
        }
        if (!collector.distinct) {
            throw new SubsetRefusal("The subset answers sets: write RETURN DISTINCT.");
        }
        final List<String> order = collector.nodeOrder;
        final Concept start = this.resolver.concept(collector.labels.get(order.getFirst()));
        final Map<String, Object> filters = new LinkedHashMap<>();
        collector.properties.getOrDefault(order.getFirst(), Map.of()).forEach((attribute, parameter) -> {
            this.resolver.requireAttribute(start, attribute);
            if (!parameters.containsKey(parameter)) {
                throw new SubsetRefusal("The parameter $" + parameter + " has no value.");
            }
            filters.put(attribute, parameters.get(parameter));
        });
        final List<GraphPattern.Step> steps = new ArrayList<>();
        Concept current = start;
        for (int i = 0; i < collector.relationships.size(); i++) {
            final Hop hop = collector.relationships.get(i);
            final var relation = this.resolver.relation(current, hop.type());
            final Concept target = this.resolver.target(relation);
            final String label = collector.labels.get(order.get(i + 1));
            if (label != null && !label.equals(target.name())) {
                throw new SubsetRefusal("(" + order.get(i + 1) + ":" + label + ") is no target of "
                        + relation.name() + ", which reaches " + target.name() + ".");
            }
            if (collector.properties.containsKey(order.get(i + 1))) {
                throw new SubsetRefusal("The subset filters only the start node.");
            }
            steps.add(new GraphPattern.Step(relation, target, hop.minimum(), hop.maximum()));
            current = target;
        }
        final String last = order.getLast();
        final List<String> selected = new ArrayList<>();
        for (final String[] returned : collector.returned) {
            if (!returned[0].equals(last)) {
                throw new SubsetRefusal("The subset returns properties of the last node, not of " + returned[0] + ".");
            }
            this.resolver.requireAttribute(current, returned[1]);
            selected.add(returned[1]);
        }
        return new GraphPattern(start, filters, steps, selected);
    }

    private record Hop(String type, int minimum, Integer maximum) {
    }

    private static final class Collector implements Visitor {
        private final List<String> nodeOrder = new ArrayList<>();
        private final Map<String, String> labels = new LinkedHashMap<>();
        private final Map<String, Map<String, String>> properties = new LinkedHashMap<>();
        private final List<Hop> relationships = new ArrayList<>();
        private final List<String[]> returned = new ArrayList<>();
        private int matches;
        private boolean distinct;
        private boolean inReturn;
        private String node;
        private String[] property;
        private Relationship relationship;
        private RelationshipLength length;

        @Override
        public void enter(final Visitable visitable) {
            final String kind = visitable.getClass().getSimpleName();
            if (!ALLOWED.contains(kind)) {
                throw new SubsetRefusal("The subset does not answer " + kind + ".");
            }
            switch (visitable) {
                case Match match -> {
                    if (match.isOptional()) {
                        throw new SubsetRefusal("The subset does not answer OPTIONAL MATCH.");
                    }
                    this.matches++;
                }
                case Node found when !this.inReturn -> {
                    this.node = found.getSymbolicName().map(SymbolicName::getValue)
                            .orElseThrow(() -> new SubsetRefusal("Every node of the subset is named."));
                    if (!this.nodeOrder.contains(this.node)) {
                        this.nodeOrder.add(this.node);
                    }
                }
                case NodeLabel label -> {
                    final String previous = this.labels.put(this.node, label.getValue());
                    if (previous != null && !previous.equals(label.getValue())) {
                        throw new SubsetRefusal("A node of the subset has one label.");
                    }
                }
                case KeyValueMapEntry entry -> {
                    if (!(entry.getValue() instanceof Parameter<?> parameter)) {
                        throw new SubsetRefusal("A property of the subset is compared with a parameter, not "
                                + entry.getValue().getClass().getSimpleName() + ".");
                    }
                    this.properties.computeIfAbsent(this.node, ignored -> new LinkedHashMap<>())
                            .put(entry.getKey(), parameter.getName());
                }
                case Relationship found -> {
                    closeRelationship();
                    this.relationship = found;
                    this.length = null;
                    if (found.getDetails().getDirection() != Relationship.Direction.LTR) {
                        throw new SubsetRefusal("A relationship of the subset points to the right.");
                    }
                    if (found.getDetails().getTypes().size() != 1) {
                        throw new SubsetRefusal("A relationship of the subset has exactly one type.");
                    }
                }
                case RelationshipLength found -> this.length = found;
                case org.neo4j.cypherdsl.core.Return ignored -> {
                    closeRelationship();
                    this.inReturn = true;
                }
                case org.neo4j.cypherdsl.core.internal.Distinct ignored -> this.distinct = true;
                case org.neo4j.cypherdsl.core.Property ignored when this.inReturn -> this.property = new String[2];
                case SymbolicName name when this.inReturn && this.property != null -> {
                    if (this.property[0] == null) {
                        this.property[0] = name.getValue();
                    } else {
                        this.property[1] = name.getValue();
                        this.returned.add(this.property);
                        this.property = null;
                    }
                }
                case SymbolicName ignored when this.inReturn -> throw new SubsetRefusal(
                        "The subset returns properties, not whole nodes.");
                default -> {
                }
            }
        }

        private void closeRelationship() {
            if (this.relationship == null) {
                return;
            }
            final String type = this.relationship.getDetails().getTypes().getFirst();
            if (this.length == null) {
                this.relationships.add(new Hop(type, 1, 1));
            } else {
                final int minimum = this.length.getMinimum() == null ? 1 : this.length.getMinimum();
                if (minimum < 1) {
                    throw new SubsetRefusal("A path of the subset has at least one hop.");
                }
                this.relationships.add(new Hop(type, minimum, this.length.isUnbounded() ? null
                        : this.length.getMaximum()));
            }
            this.relationship = null;
        }
    }
}

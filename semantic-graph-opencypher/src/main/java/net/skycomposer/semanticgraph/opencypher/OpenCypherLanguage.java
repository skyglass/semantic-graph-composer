package net.skycomposer.semanticgraph.opencypher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.neo4j.cypherdsl.core.FunctionInvocation;
import org.neo4j.cypherdsl.core.KeyValueMapEntry;
import org.neo4j.cypherdsl.core.Literal;
import org.neo4j.cypherdsl.core.Match;
import org.neo4j.cypherdsl.core.Node;
import org.neo4j.cypherdsl.core.NodeLabel;
import org.neo4j.cypherdsl.core.Operator;
import org.neo4j.cypherdsl.core.Parameter;
import org.neo4j.cypherdsl.core.Relationship;
import org.neo4j.cypherdsl.core.SymbolicName;
import org.neo4j.cypherdsl.core.Where;
import org.neo4j.cypherdsl.core.ast.Visitable;
import org.neo4j.cypherdsl.core.ast.Visitor;
import org.neo4j.cypherdsl.core.internal.RelationshipLength;
import org.neo4j.cypherdsl.parser.CypherParser;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.QueryLanguage;
import net.skycomposer.semanticgraph.model.query.QueryPath;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/**
 * The read-only subset of openCypher (ADR-57): one {@code MATCH} of a path of named nodes, each with the label of its
 * concept, relationships with one type to the right (or undirected for a symmetric relationship) and an optional
 * length, equality filters on the start node (an inline map or {@code WHERE ... AND ...}) with parameters or literals,
 * and {@code RETURN DISTINCT} of the last node's attributes. Every literal becomes a value of the semantic query, so
 * the plugin's SQL binds it; no text of the query reaches SQL. Every other element is refused by its name.
 */
public final class OpenCypherLanguage implements QueryLanguage {
    private static final Set<String> ALLOWED = Set.of("ClausesBasedStatement", "Match", "Pattern", "RelationshipChain",
            "InternalRelationshipImpl", "InternalNodeImpl", "SymbolicName", "NodeLabel", "Properties", "MapExpression",
            "KeyValueMapEntry", "Parameter", "Details", "RelationshipTypes", "RelationshipLength", "Return", "Distinct",
            "ReturnBody", "ExpressionList", "AliasedExpression", "InternalPropertyImpl", "PropertyLookup", "Where", "Comparison",
            "CompoundCondition", "Operator", "StringLiteral", "NumberLiteral", "BooleanLiteral");
    private static final Map<String, String> CONSTRUCTS = Map.ofEntries(Map.entry("Order", "ORDER BY"),
            Map.entry("SortItem", "ORDER BY"), Map.entry("Skip", "SKIP"), Map.entry("Limit", "LIMIT"),
            Map.entry("Create", "CREATE"), Map.entry("Merge", "MERGE"), Map.entry("Set", "SET"),
            Map.entry("Delete", "DELETE"), Map.entry("Remove", "REMOVE"), Map.entry("With", "WITH"),
            Map.entry("Unwind", "UNWIND"), Map.entry("UnionQueryImpl", "UNION"), Map.entry("UnionPart", "UNION"));

    @Override
    public String name() {
        return "openCypher";
    }

    // [impl -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    @Override
    public SemanticQuery parse(final SemanticModel model, final String text, final Map<String, ?> parameters) {
        final Collector collector = new Collector(parameters);
        final org.neo4j.cypherdsl.core.Statement statement;
        try {
            statement = CypherParser.parse(text);
        } catch (final RuntimeException unreadable) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-TRN-15", "The query cannot be read as openCypher: "
                    + unreadable.getMessage(), "Correct the query at the place the message names."), unreadable);
        }
        statement.accept(collector);
        collector.closeRelationship();
        if (collector.matches != 1) {
            throw outside("a statement without exactly one MATCH (it has " + collector.matches + ")");
        }
        if (!collector.distinct) {
            throw refusal("E-SGR-TRN-9", "The openCypher query returns its rows without DISTINCT, but the subset answers"
                    + " sets.", "Write RETURN DISTINCT.");
        }
        final List<String> order = collector.nodeOrder;
        final String start = order.getFirst();
        SemanticQuery query = SemanticQuery.from(collector.labels.get(start));
        for (final Map.Entry<String, Object> filter : collector.filters.getOrDefault(start, Map.of()).entrySet()) {
            query = query.where(filter.getKey(), filter.getValue());
        }
        for (final String node : collector.filters.keySet()) {
            if (!node.equals(start)) {
                throw outside("a filter on " + node + ", which is not the start node " + start);
            }
        }
        Concept current = model.concept(collector.labels.get(start)).orElse(null);
        for (int i = 0; i < collector.hops.size(); i++) {
            final Hop hop = collector.hops.get(i);
            final String node = order.get(i + 1);
            String type = hop.type();
            if (current != null) {
                // A relationship by its name (paidTo) or by its edge label (PAID_TO), as toCypher shows it.
                final Concept from = current;
                final var relation = from.relation(type).or(() -> from.relations().stream()
                        .filter(candidate -> Names.edgeLabel(candidate).equals(hop.type())).findFirst()).orElse(null);
                if (relation != null) {
                    if (hop.undirected() && !relation.symmetric()) {
                        throw refusal("E-SGR-TRN-11", "The openCypher query follows " + current.name() + "."
                                + relation.name() + " without a direction, but it is not symmetric.", "Write it to"
                                        + " the right, (" + order.get(i) + ")-[:" + relation.name() + "]->(" + node
                                        + "), or declare the relationship symmetric.");
                    }
                    final String label = collector.labels.get(node);
                    if (label != null && !label.equals(relation.target())) {
                        throw refusal("E-SGR-TRN-14", "The node " + node + " of the openCypher query has the label "
                                + label + ", but " + current.name() + "." + relation.name() + " reaches "
                                + relation.target() + ".", "Give " + node + " the label " + relation.target()
                                        + ", or leave the label out.");
                    }
                    type = relation.name();
                    current = model.concept(relation.target()).orElse(null);
                }
            }
            query = query.follow(type, hop.length());
        }
        final String last = order.getLast();
        final List<String> selected = new ArrayList<>();
        for (final String[] returned : collector.returned) {
            if (!returned[0].equals(last)) {
                throw refusal("E-SGR-TRN-10", "The openCypher query returns attributes of " + returned[0]
                        + ", but the subset returns only those of the node its path ends at, " + last + ".",
                        "Return attributes of " + last + " only, or start the path at " + returned[0] + ".");
            }
            selected.add(returned[1]);
        }
        query = query.select(selected.toArray(String[]::new));
        QueryPath.resolve(model, query);
        return query;
    }

    private static SemanticGraphException outside(final String construct) {
        return refusal("E-SGR-TRN-8", "The openCypher query has " + construct + ", which is outside the subset the"
                + " library answers.", "Ask one MATCH of a path with filters on its start and RETURN DISTINCT of"
                        + " the last node's attributes; ask the rest as native SQL of the application.");
    }

    private static SemanticGraphException refusal(final String code, final String what, final String mitigation) {
        return new SemanticGraphException(ErrorMessage.of(code, what, mitigation));
    }

    private record Hop(String type, PathLength length, boolean undirected) {
    }

    private static final class Collector implements Visitor {
        private final Map<String, ?> parameters;
        private final List<String> nodeOrder = new ArrayList<>();
        private final Map<String, String> labels = new LinkedHashMap<>();
        private final Map<String, Map<String, Object>> filters = new LinkedHashMap<>();
        private final List<Hop> hops = new ArrayList<>();
        private final List<String[]> returned = new ArrayList<>();
        private int matches;
        private boolean distinct;
        private boolean inWhere;
        private boolean inReturn;
        private final Set<String> aliases = new java.util.HashSet<>();
        private String alias;
        private String node;
        private String[] property;
        private String[] compared;
        private Relationship relationship;
        private RelationshipLength length;

        Collector(final Map<String, ?> parameters) {
            this.parameters = parameters;
        }

        @Override
        public void enter(final Visitable visitable) {
            final String kind = visitable.getClass().getSimpleName();
            if (visitable instanceof FunctionInvocation function) {
                throw outside("the function " + function.getFunctionName());
            }
            if (!ALLOWED.contains(kind)) {
                throw outside(CONSTRUCTS.getOrDefault(kind, kind));
            }
            switch (visitable) {
                case Match match -> {
                    if (match.isOptional()) {
                        throw outside("OPTIONAL MATCH");
                    }
                    this.matches++;
                }
                case Node found when !this.inWhere && !this.inReturn -> {
                    this.node = found.getSymbolicName().map(SymbolicName::getValue)
                            .orElseThrow(() -> outside("a node without a name"));
                    if (!this.nodeOrder.contains(this.node)) {
                        this.nodeOrder.add(this.node);
                    }
                }
                case NodeLabel label -> {
                    final String previous = this.labels.put(this.node, label.getValue());
                    if (previous != null && !previous.equals(label.getValue())) {
                        throw outside("a node with two labels, " + previous + " and " + label.getValue());
                    }
                }
                case KeyValueMapEntry entry -> filter(this.node, entry.getKey(), entry.getValue());
                case Relationship found -> {
                    closeRelationship();
                    this.relationship = found;
                    this.length = null;
                    if (found.getDetails().getTypes().size() != 1) {
                        throw outside("a relationship without exactly one type");
                    }
                    if (found.getDetails().getDirection() == Relationship.Direction.RTL) {
                        throw refusal("E-SGR-TRN-11", "The openCypher query follows "
                                + found.getDetails().getTypes().getFirst() + " to the left.", "Write the path in the"
                                        + " direction the relationship is stored, to the right.");
                    }
                }
                case RelationshipLength found -> this.length = found;
                case Where ignored -> {
                    closeRelationship();
                    this.inWhere = true;
                }
                case Operator operator when this.inWhere -> {
                    if (operator != Operator.EQUALITY && operator != Operator.AND) {
                        throw outside("the operator " + operator.getRepresentation());
                    }
                }
                case org.neo4j.cypherdsl.core.Comparison ignored when this.inWhere -> this.compared = new String[2];
                case org.neo4j.cypherdsl.core.Return ignored -> {
                    closeRelationship();
                    this.inWhere = false;
                    this.inReturn = true;
                }
                case org.neo4j.cypherdsl.core.internal.Distinct ignored -> this.distinct = true;
                case org.neo4j.cypherdsl.core.AliasedExpression aliased when this.inReturn -> {
                    // RETURN n.title AS title, as toCypher shows a query: the alias must be the attribute's name.
                    this.alias = aliased.getAlias();
                    this.aliases.add(this.alias);
                }
                case SymbolicName name when this.inReturn && this.property == null
                        && this.aliases.contains(name.getValue()) -> {
                }
                case org.neo4j.cypherdsl.core.Property ignored when this.inWhere || this.inReturn ->
                    this.property = new String[2];
                case SymbolicName name when (this.inWhere || this.inReturn) && this.property != null -> {
                    if (this.property[0] == null) {
                        this.property[0] = name.getValue();
                    } else {
                        this.property[1] = name.getValue();
                        if (this.inReturn) {
                            if (this.alias != null && !this.alias.equals(this.property[1])) {
                                throw outside("the alias " + this.alias + " of " + this.property[1]);
                            }
                            this.alias = null;
                            this.returned.add(this.property);
                        } else if (this.compared != null) {
                            this.compared = this.property;
                        }
                        this.property = null;
                    }
                }
                case SymbolicName name when this.inReturn -> throw outside("the whole node " + name.getValue()
                        + " returned");
                case Parameter<?> parameter when this.inWhere && this.compared != null -> {
                    filter(this.compared[0], this.compared[1], parameter);
                    this.compared = null;
                }
                case Literal<?> literal when this.inWhere && this.compared != null -> {
                    filter(this.compared[0], this.compared[1], literal);
                    this.compared = null;
                }
                default -> {
                }
            }
        }

        private void filter(final String on, final String attribute, final Object expression) {
            final Object value = switch (expression) {
                case Parameter<?> parameter -> {
                    if (!this.parameters.containsKey(parameter.getName())) {
                        throw refusal("E-SGR-TRN-13", "The openCypher query names the parameter $"
                                + parameter.getName() + ", which has no value.", "Pass a value for "
                                        + parameter.getName() + " with the query.");
                    }
                    yield this.parameters.get(parameter.getName());
                }
                case Literal<?> literal -> literal.getContent();
                default -> throw outside("a filter compared with " + expression.getClass().getSimpleName());
            };
            this.filters.computeIfAbsent(on, ignored -> new LinkedHashMap<>()).put(attribute, value);
        }

        private void closeRelationship() {
            if (this.relationship == null) {
                return;
            }
            final String type = this.relationship.getDetails().getTypes().getFirst();
            final boolean undirected = this.relationship.getDetails().getDirection() != Relationship.Direction.LTR;
            final PathLength path;
            if (this.length == null) {
                path = PathLength.one();
            } else {
                final int minimum = this.length.getMinimum() == null ? 1 : this.length.getMinimum();
                path = this.length.isUnbounded() || this.length.getMaximum() == null
                        ? new PathLength(minimum, null) : new PathLength(minimum, this.length.getMaximum());
            }
            this.hops.add(new Hop(type, path, undirected));
            this.relationship = null;
        }
    }
}

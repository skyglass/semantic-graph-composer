package net.skycomposer.semanticgraph.translator.graph;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.translator.Names;
import net.skycomposer.semanticgraph.translator.sql.SqlDialect;

/**
 * Translates a semantic model into the property graph of Apache AGE (ADR-7): the graph, a vertex label per aggregate and
 * entity, and an edge label per relationship between them. A value object becomes a property map of its owner's
 * vertex. Every statement is SQL that calls AGE's catalog functions, and can run again without effect.
 */
public final class GraphSchemaTranslator {
    private final SqlDialect dialect;
    private final String graph;

    /**
     * @param dialect the SQL dialect of the literals
     * @param graph   the name of the graph
     */
    public GraphSchemaTranslator(final SqlDialect dialect, final String graph) {
        this.dialect = dialect;
        this.graph = graph;
    }

    /**
     * @param model a valid semantic model
     * @return the statements that create the graph and its labels, in order
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public List<String> translate(final SemanticModel model) {
        final String name = this.dialect.literal(this.graph);
        final List<String> statements = new ArrayList<>();
        statements.add("SELECT ag_catalog.create_graph(" + name + ") WHERE NOT EXISTS (SELECT 1 FROM ag_catalog.ag_graph"
                + " WHERE name = " + name + ")");
        final Set<String> edges = new LinkedHashSet<>();
        for (final Concept concept : model.concepts()) {
            if (concept.stored()) {
                statements.add(label("create_vlabel", Names.vertexLabel(concept)));
                for (final Relationship relation : concept.relations()) {
                    if (model.requireConcept(relation.target()).stored()) {
                        edges.add(Names.edgeLabel(relation));
                    }
                }
            }
        }
        edges.forEach(edge -> statements.add(label("create_elabel", edge)));
        return List.copyOf(statements);
    }

    private String label(final String function, final String label) {
        final String name = this.dialect.literal(this.graph);
        final String literal = this.dialect.literal(label);
        return "SELECT ag_catalog." + function + "(" + name + ", " + literal + ") WHERE NOT EXISTS (SELECT 1 FROM"
                + " ag_catalog.ag_label l JOIN ag_catalog.ag_graph g ON l.graph = g.graphid WHERE g.name = " + name
                + " AND l.name = " + literal + ")";
    }
}

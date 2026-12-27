package net.skycomposer.semanticgraph.gateway.research;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** Resolves the names a query uses against the semantic model, the same for every language. */
final class PatternResolver {
    private final SemanticModel model;

    PatternResolver(final SemanticModel model) {
        this.model = model;
    }

    Concept concept(final String name) {
        return this.model.concept(name).filter(Concept::stored)
                .orElseThrow(() -> new SubsetRefusal("No stored concept '" + name + "'."));
    }

    /** By the relationship's name or its edge label ({@code paidTo} or {@code PAID_TO}). */
    Relationship relation(final Concept source, final String name) {
        return source.relations().stream()
                .filter(relation -> relation.name().equals(name) || Names.edgeLabel(relation).equals(name))
                .findFirst().orElseThrow(() -> new SubsetRefusal("'" + source.name() + "' has no relationship '"
                        + name + "'."));
    }

    boolean isAttribute(final Concept concept, final String name) {
        return concept.attribute(name).isPresent();
    }

    void requireAttribute(final Concept concept, final String name) {
        if (!isAttribute(concept, name)) {
            throw new SubsetRefusal("'" + concept.name() + "' has no attribute '" + name + "'.");
        }
    }

    Concept target(final Relationship relation) {
        return this.model.requireConcept(relation.target());
    }
}

package net.skycomposer.semanticgraph.model;

import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;

/** Small semantic models for the tests. */
final class TestModels {
    private TestModels() {
    }

    static Concept aggregate(final String name, final String identity, final List<Relationship> relations) {
        return new Concept(name, "com.example.shop." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute("title", Datatype.TEXT, false)),
                relations, List.of(), false);
    }

    static Relationship many(final String name, final String target, final String inverse) {
        return new Relationship(name, target, Cardinality.MANY, inverse, false, false);
    }

    static SemanticModel model(final Concept... concepts) {
        return new SemanticModel("urn:semantic-graph:com.example.shop#", "shop", List.of(concepts), List.of());
    }
}

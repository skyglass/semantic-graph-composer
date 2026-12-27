package net.skycomposer.semanticgraph.translator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** Builds semantic models step by step, as the scenarios describe them. */
public final class ModelBuilder {
    private record Draft(ConceptKind kind, Attribute identity, List<Attribute> attributes, List<Relationship> relations,
            boolean asynchronousWrites) {
    }

    private final Map<String, Draft> concepts = new LinkedHashMap<>();

    /** @return the shop of the scenarios: a customer placed many orders, and an order contains many products */
    public static ModelBuilder shop() {
        return new ModelBuilder().aggregate("Customer", "customerId", "fullName", "TEXT")
                .aggregate("Order", "orderId", "total", "DECIMAL").aggregate("Product", "productId", "title", "TEXT")
                .relation("placed", "Customer", "Order", Cardinality.MANY, false)
                .relation("contains", "Order", "Product", Cardinality.MANY, false);
    }

    public ModelBuilder aggregate(final String name, final String identity, final String attribute, final String type) {
        this.concepts.put(name, new Draft(ConceptKind.AGGREGATE, new Attribute(identity, Datatype.TEXT, true),
                attribute == null ? new ArrayList<>() : new ArrayList<>(List.of(new Attribute(attribute,
                        Datatype.valueOf(type), false))), new ArrayList<>(), false));
        return this;
    }

    public ModelBuilder enumeration(final String name, final String identity, final String attribute,
            final String type, final List<String> values) {
        this.concepts.put(name, new Draft(ConceptKind.AGGREGATE, new Attribute(identity, Datatype.TEXT, true),
                new ArrayList<>(List.of(new Attribute(attribute, Datatype.valueOf(type), false).withValues(values))),
                new ArrayList<>(), false));
        return this;
    }

    public ModelBuilder valueObject(final String name, final String attribute, final String type) {
        this.concepts.put(name, new Draft(ConceptKind.VALUE_OBJECT, null,
                new ArrayList<>(List.of(new Attribute(attribute, Datatype.valueOf(type), false))), new ArrayList<>(),
                false));
        return this;
    }

    public ModelBuilder relation(final String name, final String source, final String target,
            final Cardinality cardinality, final boolean transitive) {
        this.concepts.get(source).relations().add(new Relationship(name, target, cardinality, "", transitive, false));
        return this;
    }

    public ModelBuilder symmetric(final String name, final String source, final String target,
            final Cardinality cardinality) {
        this.concepts.get(source).relations().add(new Relationship(name, target, cardinality, "", false, true));
        return this;
    }

    public ModelBuilder asynchronous(final String name) {
        final Draft draft = this.concepts.get(name);
        this.concepts.put(name, new Draft(draft.kind(), draft.identity(), draft.attributes(), draft.relations(), true));
        return this;
    }

    public SemanticModel build() {
        final List<Concept> built = new ArrayList<>();
        this.concepts.forEach((name, draft) -> built.add(new Concept(name, "com.example.shop." + name, draft.kind(), "",
                "", List.of(), draft.identity(), draft.attributes(), draft.relations(), List.of(),
                draft.asynchronousWrites())));
        return new SemanticModel("urn:semantic-graph:com.example.shop#", "shop", built, List.of());
    }
}

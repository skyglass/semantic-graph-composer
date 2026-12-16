package net.skycomposer.semanticgraph.gateway;

import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * The three-aggregate model of the integration tests, in neutral terms until the driving example is chosen: a customer,
 * a product with asynchronous writes, and a shipment that refers to one customer and many products.
 */
public final class ShopModel {
    /** The model. */
    public static final SemanticModel MODEL = new SemanticModel("urn:semantic-graph:com.example.shop#", "shop", List.of(
            aggregate("Customer", "customerId", List.of(text("fullName")), List.of(), false),
            aggregate("Product", "productId", List.of(text("title")), List.of(), true),
            aggregate("Shipment", "shipmentId", List.of(text("destination")), List.of(
                    new Relationship("customer", "Customer", Cardinality.OPTIONAL, "", false, false),
                    new Relationship("products", "Product", Cardinality.MANY, "", false, false)), false)),
            List.of());

    private ShopModel() {
    }

    private static Concept aggregate(final String name, final String identity, final List<Attribute> attributes,
            final List<Relationship> relations, final boolean asynchronous) {
        return new Concept(name, "com.example.shop." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), attributes, relations, List.of(), asynchronous);
    }

    private static Attribute text(final String name) {
        return new Attribute(name, Datatype.TEXT, false);
    }
}

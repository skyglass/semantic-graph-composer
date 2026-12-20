package net.skycomposer.semanticgraph.gateway.repository;

import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;

/** The concepts of {@link Payment}, {@link Wallet}, and {@link Customer}, as the annotation processor compiles them. */
final class RepositoryModels {
    private RepositoryModels() {
    }

    static Concept payment(final String identity, final String attribute, final Datatype type) {
        return new Concept("Payment", Payment.class.getName(), ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute(attribute, type, false),
                        new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(), true, "version");
    }

    static Concept receipt(final boolean asynchronousWrites) {
        return new Concept("Receipt", Receipt.class.getName(), ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("receiptId", Datatype.TEXT, true), List.of(new Attribute("amount", Datatype.DECIMAL,
                        true)), List.of(), List.of(), asynchronousWrites, "", true);
    }

    static Concept member(final List<String> tiers) {
        return new Concept("Member", Member.class.getName(), ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("memberId", Datatype.TEXT, true), List.of(new Attribute("tier", Datatype.TEXT, false)
                        .withValues(tiers), new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(),
                false, "version");
    }

    static Concept wallet() {
        return new Concept("Wallet", Wallet.class.getName(), ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("walletId", Datatype.TEXT, true), List.of(new Attribute("balance", Datatype.DECIMAL,
                        false), new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(), true,
                "version");
    }

    static Concept customer(final String identity, final String attribute, final Datatype type,
            final String relation, final String target) {
        return new Concept("Customer", Customer.class.getName(), ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute(attribute, type, false),
                        new Attribute("version", Datatype.BIGINT, true)), List.of(new Relationship(relation, target,
                                Cardinality.MANY, "", false, false)), List.of(), false, "version");
    }
}

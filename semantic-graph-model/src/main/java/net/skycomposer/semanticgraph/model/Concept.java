package net.skycomposer.semanticgraph.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A concept of the subject area.
 *
 * @param name               the concept's name, in upper camel case, such as {@code Customer}
 * @param javaType           the qualified name of the Java type that declares it
 * @param kind               its kind in domain-driven design
 * @param label              its human-readable label
 * @param definition         its definition, in the words of the domain experts; empty when it has none
 * @param broader            the names of the broader concepts it is a kind of
 * @param identity           its identity; {@code null} for a value object or a concept of the taxonomy
 * @param attributes         its attributes, without its identity
 * @param relations          its relationships to other concepts
 * @param rules              its business rules
 * @param asynchronousWrites whether its writes go to the gateway asynchronously
 */
public record Concept(String name, String javaType, ConceptKind kind, String label, String definition,
        List<String> broader, Attribute identity, List<Attribute> attributes, List<Relationship> relations,
        List<BusinessRule> rules, boolean asynchronousWrites) {
    /** Checks the concept. */
    public Concept {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        label = label == null || label.isEmpty() ? name : label;
        definition = definition == null ? "" : definition;
        broader = List.copyOf(broader);
        attributes = List.copyOf(attributes);
        relations = List.copyOf(relations);
        rules = List.copyOf(rules);
    }

    /** @return whether instances have an identity, a table, and a vertex of their own */
    public boolean stored() {
        return this.kind.stored();
    }

    /**
     * @param attributeName an attribute's name
     * @return the identity or attribute of that name
     */
    public Optional<Attribute> attribute(final String attributeName) {
        return Stream.concat(Stream.ofNullable(this.identity), this.attributes.stream())
                .filter(attribute -> attribute.name().equals(attributeName)).findFirst();
    }

    /**
     * @param relationName a relationship's name
     * @return the relationship of that name
     */
    public Optional<Relationship> relation(final String relationName) {
        return this.relations.stream().filter(relation -> relation.name().equals(relationName)).findFirst();
    }

    /** @return the identity followed by the attributes */
    public List<Attribute> identityAndAttributes() {
        return Stream.concat(Stream.ofNullable(this.identity), this.attributes.stream()).toList();
    }
}

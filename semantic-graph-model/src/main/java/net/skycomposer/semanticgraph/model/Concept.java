package net.skycomposer.semanticgraph.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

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
 * @param version            the name of its version attribute ({@code @AggregateVersion}); empty when it has none
 * @param appendOnly         whether it is only inserted and never changed or deleted (ADR-43)
 */
public record Concept(String name, String javaType, ConceptKind kind, String label, String definition,
        List<String> broader, Attribute identity, List<Attribute> attributes, List<Relationship> relations,
        List<BusinessRule> rules, boolean asynchronousWrites,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String version,
        @JsonInclude(JsonInclude.Include.NON_DEFAULT) @JsonSetter(nulls = Nulls.AS_EMPTY) boolean appendOnly) {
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
        version = version == null ? "" : version;
    }

    /**
     * A concept without a version.
     *
     * @param name               the concept's name
     * @param javaType           the qualified name of the Java type that declares it
     * @param kind               its kind in domain-driven design
     * @param label              its human-readable label
     * @param definition         its definition
     * @param broader            the names of the broader concepts
     * @param identity           its identity
     * @param attributes         its attributes, without its identity
     * @param relations          its relationships to other concepts
     * @param rules              its business rules
     * @param asynchronousWrites whether its writes go to the gateway asynchronously
     */
    public Concept(final String name, final String javaType, final ConceptKind kind, final String label,
            final String definition, final List<String> broader, final Attribute identity,
            final List<Attribute> attributes, final List<Relationship> relations, final List<BusinessRule> rules,
            final boolean asynchronousWrites) {
        this(name, javaType, kind, label, definition, broader, identity, attributes, relations, rules,
                asynchronousWrites, "");
    }

    /**
     * A concept that may change.
     *
     * @param name               the concept's name
     * @param javaType           the qualified name of the Java type that declares it
     * @param kind               its kind in domain-driven design
     * @param label              its human-readable label
     * @param definition         its definition
     * @param broader            the names of the broader concepts
     * @param identity           its identity
     * @param attributes         its attributes, without its identity
     * @param relations          its relationships to other concepts
     * @param rules              its business rules
     * @param asynchronousWrites whether its writes go to the gateway asynchronously
     * @param version            the name of its version attribute; empty when it has none
     */
    public Concept(final String name, final String javaType, final ConceptKind kind, final String label,
            final String definition, final List<String> broader, final Attribute identity,
            final List<Attribute> attributes, final List<Relationship> relations, final List<BusinessRule> rules,
            final boolean asynchronousWrites, final String version) {
        this(name, javaType, kind, label, definition, broader, identity, attributes, relations, rules,
                asynchronousWrites, version, false);
    }

    /** @return its version attribute, when it has one */
    public Optional<Attribute> versionAttribute() {
        return this.version.isEmpty() ? Optional.empty() : attribute(this.version);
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

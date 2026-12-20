package net.skycomposer.semanticgraph.model.change;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;

/** One step of a change of the semantic model, in the order a migration applies them. */
public sealed interface ModelChangeStep {
    /** @return the concept the step changes, as the model has it after the change, or before a removal */
    Concept concept();

    /**
     * A new concept.
     *
     * @param concept the concept
     */
    record AddConcept(Concept concept) implements ModelChangeStep {
    }

    /**
     * A new attribute of a concept that was there before.
     *
     * @param concept   the concept
     * @param attribute the attribute, never required
     */
    record AddAttribute(Concept concept, Attribute attribute) implements ModelChangeStep {
    }

    /**
     * A new relationship of a concept that was there before.
     *
     * @param concept  the concept
     * @param relation the relationship, never to exactly one target
     */
    record AddRelationship(Concept concept, Relationship relation) implements ModelChangeStep {
    }

    /**
     * A required attribute becomes optional.
     *
     * @param concept   the concept
     * @param attribute the attribute, now optional
     */
    record MakeOptional(Concept concept, Attribute attribute) implements ModelChangeStep {
    }

    /**
     * A member deprecated for removal in this change; its column stays.
     *
     * @param concept the concept
     * @param member  the attribute's or relationship's name
     * @param since   the version text of its {@code @Deprecated}
     */
    record Deprecate(Concept concept, String member, String since) implements ModelChangeStep {
    }

    /**
     * The values of an attribute deprecated in this change are copied into its successor.
     *
     * @param concept   the concept
     * @param from      the deprecated attribute
     * @param successor the attribute that replaces it
     */
    record CopyValues(Concept concept, Attribute from, Attribute successor) implements ModelChangeStep {
    }

    /**
     * The allowed values of an attribute change: values are added, deprecated values are removed, or the attribute
     * takes any value again (ADR-44).
     *
     * @param concept   the concept
     * @param attribute the attribute, with its new allowed values; none when it takes any value
     */
    record ChangeValues(Concept concept, Attribute attribute) implements ModelChangeStep {
    }

    /**
     * A deprecated attribute is removed.
     *
     * @param concept   the concept, as the previous model has it
     * @param attribute the attribute
     */
    record RemoveAttribute(Concept concept, Attribute attribute) implements ModelChangeStep {
    }

    /**
     * A deprecated relationship is removed.
     *
     * @param concept  the concept, as the previous model has it
     * @param relation the relationship
     */
    record RemoveRelationship(Concept concept, Relationship relation) implements ModelChangeStep {
    }
}

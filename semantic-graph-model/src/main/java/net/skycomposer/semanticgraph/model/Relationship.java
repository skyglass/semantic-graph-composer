package net.skycomposer.semanticgraph.model;

import java.util.Objects;

import net.skycomposer.semanticgraph.annotation.Cardinality;

/**
 * A relationship from a concept to a target concept.
 *
 * @param name        the relationship's name, a verb phrase in lower camel case, such as {@code placed}
 * @param target      the name of the target concept
 * @param cardinality how many targets one source has, never {@link Cardinality#INFERRED}
 * @param inverse     the name of the relationship read from the target; empty when it has none
 * @param transitive  whether it holds along a chain
 * @param symmetric   whether it holds in both directions
 */
public record Relationship(String name, String target, Cardinality cardinality, String inverse, boolean transitive,
        boolean symmetric) {
    /** Checks the relationship. */
    public Relationship {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(cardinality, "cardinality");
        inverse = inverse == null ? "" : inverse;
        if (cardinality == Cardinality.INFERRED) {
            throw new IllegalArgumentException("The relationship " + name + " needs a cardinality.");
        }
    }

    /** @return whether the relationship has an inverse name */
    public boolean hasInverse() {
        return !this.inverse.isEmpty();
    }
}

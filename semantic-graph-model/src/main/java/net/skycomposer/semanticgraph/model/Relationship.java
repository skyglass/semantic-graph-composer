package net.skycomposer.semanticgraph.model;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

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
 * @param deprecatedSince the model version since which it is deprecated for removal; empty when it is not
 * @param replacedBy  the member that replaces it; empty when it has none
 */
public record Relationship(String name, String target, Cardinality cardinality, String inverse, boolean transitive,
        boolean symmetric, @JsonInclude(JsonInclude.Include.NON_EMPTY) String deprecatedSince,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String replacedBy) {
    /** Checks the relationship. */
    public Relationship {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(cardinality, "cardinality");
        inverse = inverse == null ? "" : inverse;
        deprecatedSince = deprecatedSince == null ? "" : deprecatedSince;
        replacedBy = replacedBy == null ? "" : replacedBy;
        if (cardinality == Cardinality.INFERRED) {
            throw new IllegalArgumentException("The relationship " + name + " needs a cardinality.");
        }
    }

    /**
     * A relationship that is not deprecated.
     *
     * @param name        the relationship's name
     * @param target      the name of the target concept
     * @param cardinality how many targets one source has
     * @param inverse     the name of the relationship read from the target; empty when it has none
     * @param transitive  whether it holds along a chain
     * @param symmetric   whether it holds in both directions
     */
    public Relationship(final String name, final String target, final Cardinality cardinality, final String inverse,
            final boolean transitive, final boolean symmetric) {
        this(name, target, cardinality, inverse, transitive, symmetric, "", "");
    }

    /** @return whether it is deprecated for removal */
    public boolean deprecated() {
        return !this.deprecatedSince.isEmpty();
    }

    /** @return whether the relationship has an inverse name */
    public boolean hasInverse() {
        return !this.inverse.isEmpty();
    }
}

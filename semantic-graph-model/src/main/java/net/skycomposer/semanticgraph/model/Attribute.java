package net.skycomposer.semanticgraph.model;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

import net.skycomposer.semanticgraph.annotation.Datatype;

/**
 * An attribute of a concept: a named value of a datatype.
 *
 * @param name            the attribute's name, in lower camel case
 * @param type            its datatype, never {@link Datatype#INFERRED}
 * @param required        whether every instance has a value
 * @param deprecatedSince the model version since which it is deprecated for removal; empty when it is not
 * @param replacedBy      the member that replaces it; empty when it has none
 */
public record Attribute(String name, Datatype type, boolean required,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String deprecatedSince,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String replacedBy) {
    /** Checks the attribute. */
    public Attribute {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (type == Datatype.INFERRED) {
            throw new IllegalArgumentException("The attribute " + name + " needs a datatype.");
        }
        deprecatedSince = deprecatedSince == null ? "" : deprecatedSince;
        replacedBy = replacedBy == null ? "" : replacedBy;
    }

    /**
     * An attribute that is not deprecated.
     *
     * @param name     the attribute's name
     * @param type     its datatype
     * @param required whether every instance has a value
     */
    public Attribute(final String name, final Datatype type, final boolean required) {
        this(name, type, required, "", "");
    }

    /** @return whether it is deprecated for removal */
    public boolean deprecated() {
        return !this.deprecatedSince.isEmpty();
    }
}

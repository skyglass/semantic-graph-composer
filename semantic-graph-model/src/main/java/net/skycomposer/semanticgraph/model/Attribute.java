package net.skycomposer.semanticgraph.model;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

import net.skycomposer.semanticgraph.annotation.Datatype;

/**
 * An attribute of a concept: a named value of a datatype, optionally limited to a list of allowed values, an
 * enumeration (ADR-44).
 *
 * @param name             the attribute's name, in lower camel case
 * @param type             its datatype, never {@link Datatype#INFERRED}
 * @param required         whether every instance has a value
 * @param deprecatedSince  the model version since which it is deprecated for removal; empty when it is not
 * @param replacedBy       the member that replaces it; empty when it has none
 * @param values           the only values it may take, as literals of its datatype, in the order written; empty when
 *                         any value of the datatype is allowed
 * @param deprecatedValues the allowed values that are deprecated for removal in a later release; a subset of
 *                         {@code values}
 */
public record Attribute(String name, Datatype type, boolean required,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String deprecatedSince,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String replacedBy,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) @JsonSetter(nulls = Nulls.AS_EMPTY) List<String> values,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) @JsonSetter(nulls = Nulls.AS_EMPTY) List<String> deprecatedValues) {
    /** Checks the attribute. */
    public Attribute {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (type == Datatype.INFERRED) {
            throw new IllegalArgumentException("The attribute " + name + " needs a datatype.");
        }
        deprecatedSince = deprecatedSince == null ? "" : deprecatedSince;
        replacedBy = replacedBy == null ? "" : replacedBy;
        values = values == null ? List.of() : List.copyOf(values);
        deprecatedValues = deprecatedValues == null ? List.of() : List.copyOf(deprecatedValues);
    }

    /**
     * An attribute without allowed values.
     *
     * @param name            the attribute's name
     * @param type            its datatype
     * @param required        whether every instance has a value
     * @param deprecatedSince the model version since which it is deprecated; empty when it is not
     * @param replacedBy      the member that replaces it; empty when it has none
     */
    public Attribute(final String name, final Datatype type, final boolean required, final String deprecatedSince,
            final String replacedBy) {
        this(name, type, required, deprecatedSince, replacedBy, List.of(), List.of());
    }

    /**
     * An attribute that is not deprecated and has no allowed values.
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

    /** @return whether it takes only the values it lists */
    public boolean enumerated() {
        return !this.values.isEmpty();
    }

    /**
     * @param allowed the values it may take
     * @return the same attribute with these allowed values and none of them deprecated
     */
    public Attribute withValues(final List<String> allowed) {
        return new Attribute(this.name, this.type, this.required, this.deprecatedSince, this.replacedBy, allowed,
                List.of());
    }
}

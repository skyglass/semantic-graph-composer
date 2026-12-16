package net.skycomposer.semanticgraph.model;

import java.util.Objects;

import net.skycomposer.semanticgraph.annotation.Datatype;

/**
 * An attribute of a concept: a named value of a datatype.
 *
 * @param name     the attribute's name, in lower camel case
 * @param type     its datatype, never {@link Datatype#INFERRED}
 * @param required whether every instance has a value
 */
public record Attribute(String name, Datatype type, boolean required) {
    /** Checks the attribute. */
    public Attribute {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (type == Datatype.INFERRED) {
            throw new IllegalArgumentException("The attribute " + name + " needs a datatype.");
        }
    }
}

package net.skycomposer.semanticgraph.model;

import java.util.List;
import java.util.Objects;

/**
 * A domain event of an aggregate.
 *
 * @param name      the event's name, a fact in the past tense, such as {@code OrderPlaced}
 * @param javaType  the qualified name of the Java type that declares it
 * @param aggregate the name of the aggregate it happened to
 * @param version   its version
 * @param fields    its fields
 */
public record EventType(String name, String javaType, String aggregate, int version, List<Attribute> fields) {
    /** Checks the event type. */
    public EventType {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(aggregate, "aggregate");
        fields = List.copyOf(fields);
    }
}

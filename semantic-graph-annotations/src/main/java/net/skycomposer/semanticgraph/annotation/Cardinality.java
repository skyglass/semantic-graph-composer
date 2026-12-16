package net.skycomposer.semanticgraph.annotation;

/** How many targets one source of a relationship has. */
public enum Cardinality {
    /** Inferred from the field: {@link #MANY} for a collection, otherwise {@link #OPTIONAL}. */
    INFERRED,
    /** Exactly one target. */
    ONE,
    /** At most one target. */
    OPTIONAL,
    /** Any number of targets. */
    MANY
}

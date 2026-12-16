package net.skycomposer.semanticgraph.model;

/** The kind of a concept in domain-driven design, which decides how it is stored. */
public enum ConceptKind {
    /** The root of an aggregate: a table and a vertex label. */
    AGGREGATE,
    /** An entity inside an aggregate: a table and a vertex label. */
    ENTITY,
    /** A value object: kept inside its owner as JSON. */
    VALUE_OBJECT,
    /** A concept of the taxonomy only, without storage of its own. */
    CONCEPT;

    /** @return whether instances of this kind have an identity, a table, and a vertex of their own */
    public boolean stored() {
        return this == AGGREGATE || this == ENTITY;
    }
}

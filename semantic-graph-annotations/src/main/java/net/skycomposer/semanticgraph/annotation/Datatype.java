package net.skycomposer.semanticgraph.annotation;

/** The datatypes of attributes, which every SQL dialect and the graph can store. */
public enum Datatype {
    /** Inferred from the Java type of the field. */
    INFERRED,
    /** Text of any length. */
    TEXT,
    /** A 32-bit integer. */
    INTEGER,
    /** A 64-bit integer. */
    BIGINT,
    /** An exact decimal number. */
    DECIMAL,
    /** A double-precision floating-point number. */
    DOUBLE,
    /** True or false. */
    BOOLEAN,
    /** A calendar date. */
    DATE,
    /** An instant with its time zone. */
    TIMESTAMP,
    /** A universally unique identifier. */
    UUID,
    /** A JSON document. */
    JSON
}

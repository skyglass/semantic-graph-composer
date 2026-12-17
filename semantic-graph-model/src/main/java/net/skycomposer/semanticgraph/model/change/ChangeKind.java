package net.skycomposer.semanticgraph.model.change;

/** How a change of the semantic model affects the clients of the previous version (ADR-23). */
public enum ChangeKind {
    /** Nothing changed. */
    UNCHANGED,
    /** Additions, deprecations, and relaxations: every client of the previous version keeps running. */
    COMPATIBLE,
    /** A removal of an element the previous version deprecated: a new major version. */
    BREAKING
}

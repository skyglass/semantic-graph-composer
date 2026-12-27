package net.skycomposer.semanticgraph.gateway.research;

/** A construct the subset does not answer, named in its message. */
final class SubsetRefusal extends RuntimeException {
    private static final long serialVersionUID = 1L;

    SubsetRefusal(final String message) {
        super(message);
    }
}

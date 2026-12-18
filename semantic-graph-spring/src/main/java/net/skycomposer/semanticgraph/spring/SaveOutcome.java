package net.skycomposer.semanticgraph.spring;

import java.util.Optional;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * What became of an asynchronous transaction the gateway took into its write log (ADR-35).
 *
 * @param state   pending, applied, or refused
 * @param refusal why the gateway refused it, when it did: {@code E-SGR-SPR-7} when another save changed its first
 *                aggregate first, {@code E-SGR-SPR-8} otherwise
 */
public record SaveOutcome(State state, Optional<SemanticGraphException> refusal) {
    /** Not applied yet. */
    public static final SaveOutcome PENDING = new SaveOutcome(State.PENDING, Optional.empty());
    /** Applied. */
    public static final SaveOutcome APPLIED = new SaveOutcome(State.APPLIED, Optional.empty());

    /**
     * @param refusal why the gateway refused it
     * @return a refused outcome
     */
    public static SaveOutcome refused(final SemanticGraphException refusal) {
        return new SaveOutcome(State.REFUSED, Optional.of(refusal));
    }

    /** The states of an asynchronous transaction. */
    public enum State {
        /** Not applied yet. */
        PENDING,
        /** Applied: every write of it took effect. */
        APPLIED,
        /** Kept as a dead letter: none of its writes took effect. */
        REFUSED
    }
}

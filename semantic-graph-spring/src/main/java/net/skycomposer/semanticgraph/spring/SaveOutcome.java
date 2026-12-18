package net.skycomposer.semanticgraph.spring;

import java.util.Optional;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * What became of an asynchronous transaction the gateway took into its write log (ADR-35), as
 * {@code SHOW GATEWAY OUTCOME} answers it.
 *
 * @param state   pending, applied, unchanged, refused, or unknown
 * @param refusal what went wrong, when something did: {@code E-SGR-SPR-7} when another save changed its first aggregate
 *                first, {@code E-SGR-SPR-8} for another refusal, {@code E-SGR-SPR-13} when it was applied but a
 *                statement changed no row
 */
public record SaveOutcome(State state, Optional<SemanticGraphException> refusal) {
    /** Not applied yet. */
    public static final SaveOutcome PENDING = new SaveOutcome(State.PENDING, Optional.empty());
    /** Applied. */
    public static final SaveOutcome APPLIED = new SaveOutcome(State.APPLIED, Optional.empty());
    /** Not answered by the gateway. */
    public static final SaveOutcome UNKNOWN = new SaveOutcome(State.UNKNOWN, Optional.empty());

    /**
     * @param refusal why the gateway refused it
     * @return a refused outcome
     */
    public static SaveOutcome refused(final SemanticGraphException refusal) {
        return new SaveOutcome(State.REFUSED, Optional.of(refusal));
    }

    /**
     * @param lost which statements changed no row, and what to do
     * @return an outcome applied with a statement that changed no row
     */
    public static SaveOutcome unchanged(final SemanticGraphException lost) {
        return new SaveOutcome(State.UNCHANGED, Optional.of(lost));
    }

    /** The states of an asynchronous transaction. */
    public enum State {
        /** Not applied yet. */
        PENDING,
        /** Applied: every write of it took effect. */
        APPLIED,
        /**
         * Applied, but a statement that had to change a row changed none, because its aggregate was deleted meanwhile;
         * the rest of its writes took effect.
         */
        UNCHANGED,
        /** Kept as a dead letter: none of its writes took effect. */
        REFUSED,
        /**
         * Not answered: the gateway no longer remembers the key (beyond its last 100,000 asynchronous transactions),
         * or another login saved it.
         */
        UNKNOWN
    }
}

package net.skycomposer.semanticgraph.model.query;

/**
 * The number of steps a query follows a relationship: one, or a path from a minimum to an optional maximum
 * (follow-transitive-relationships-with-recursive-sql).
 *
 * @param minimum the least number of steps
 * @param maximum the most number of steps; {@code null} for any number
 */
public record PathLength(int minimum, Integer maximum) {
    private static final PathLength ONE = new PathLength(1, 1);
    private static final PathLength ANY_NUMBER = new PathLength(1, null);

    /** @return exactly one step */
    public static PathLength one() {
        return ONE;
    }

    /** @return one or more steps, any number */
    public static PathLength anyNumber() {
        return ANY_NUMBER;
    }

    /**
     * @param minimum the least number of steps
     * @param maximum the most number of steps
     * @return a path between them
     */
    public static PathLength between(final int minimum, final int maximum) {
        return new PathLength(minimum, maximum);
    }

    /** @return whether it is exactly one step */
    public boolean isOne() {
        return this.minimum == 1 && Integer.valueOf(1).equals(this.maximum);
    }

    /** @return whether it has no maximum */
    public boolean isUnbounded() {
        return this.maximum == null;
    }

    @Override
    public String toString() {
        return isOne() ? "1" : this.minimum + ".." + (this.maximum == null ? "" : this.maximum);
    }
}

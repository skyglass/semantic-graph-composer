package net.skycomposer.semanticgraph.spring;

import java.time.Duration;
import java.util.Objects;

/**
 * The limits of a semantic query against a runaway question (follow-transitive-relationships-with-recursive-sql):
 * {@code semantic-graph.query.*}.
 *
 * @param maxRows          the most rows a query may answer; more are refused
 * @param maxPathLength    the largest maximum a path may give; a path without one is bound by the statement timeout
 * @param statementTimeout how long a query with a path of more than one step may run
 */
public record QueryLimits(int maxRows, int maxPathLength, Duration statementTimeout) {
    /** 10,000 rows, a path of at most 50 steps, 30 s (maintainer, 2026-12-27). */
    public static final QueryLimits DEFAULTS = new QueryLimits(10_000, 50, Duration.ofSeconds(30));

    /** Checks the limits. */
    public QueryLimits {
        Objects.requireNonNull(statementTimeout, "statementTimeout");
        if (maxRows < 1 || maxPathLength < 1 || statementTimeout.isNegative() || statementTimeout.isZero()) {
            throw new IllegalArgumentException("Every query limit must be positive: " + maxRows + " rows, "
                    + maxPathLength + " steps, " + statementTimeout + ".");
        }
    }
}

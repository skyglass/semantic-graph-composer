package net.skycomposer.semanticgraph.model;

import java.util.Objects;

/**
 * A business rule of a concept.
 *
 * @param id        the trace ID of the rule's specification, such as {@code dom~customer-credit-limit~1}
 * @param statement the rule in the words of the domain experts
 */
public record BusinessRule(String id, String statement) {
    /** Checks the rule. */
    public BusinessRule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(statement, "statement");
    }
}

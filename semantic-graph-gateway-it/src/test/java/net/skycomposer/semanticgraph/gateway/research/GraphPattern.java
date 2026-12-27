package net.skycomposer.semanticgraph.gateway.research;

import java.util.List;
import java.util.Map;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;

/**
 * A query of the subset, resolved against the semantic model: a start concept with its equality filters, a path of
 * relationships, each of a fixed length of one or of any length between a minimum and an optional maximum, and the
 * selected attributes of the concept it ends at, answered as a set.
 *
 * @param start    the concept the query starts at
 * @param filters  the start's filters: attribute name to value
 * @param steps    the path
 * @param selected the selected attributes of the last concept
 */
record GraphPattern(Concept start, Map<String, Object> filters, List<Step> steps, List<String> selected) {
    /**
     * @param relation the relationship followed
     * @param target   the concept it reaches
     * @param minimum  the least number of hops, 1 for a fixed step
     * @param maximum  the most number of hops; {@code null} for any number
     */
    record Step(Relationship relation, Concept target, int minimum, Integer maximum) {
        boolean fixed() {
            return this.minimum == 1 && Integer.valueOf(1).equals(this.maximum);
        }
    }

    /** @return the concept the path ends at */
    Concept last() {
        return this.steps.isEmpty() ? this.start : this.steps.getLast().target();
    }
}

package net.skycomposer.semanticgraph.model.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A query in the words of the semantic model: it starts at a concept, filters by attributes, follows relationships, and
 * selects attributes of the concept it ends at. It is immutable; every method returns a new query.
 *
 * <pre>{@code
 * SemanticQuery.from("Customer").where("fullName", "Ada").follow("placed").follow("contains").select("title");
 * }</pre>
 */
public final class SemanticQuery {
    /**
     * A step of the path.
     *
     * @param concept  the concept the query starts at, for the first step; {@code null} for a later step
     * @param relation the relationship it follows, for a later step; {@code null} for the first step
     * @param filters  the filters on the concept the step reaches
     * @param length   the number of steps it follows the relationship; {@code null} for the relationship's own: one
     *                 step, or any number for a transitive relationship
     */
    public record Step(String concept, String relation, List<Filter> filters, PathLength length) {
        /** Copies the filters. */
        public Step {
            filters = List.copyOf(filters);
        }

        /**
         * A step of the relationship's own length.
         *
         * @param concept  the concept the query starts at, for the first step
         * @param relation the relationship it follows, for a later step
         * @param filters  the filters on the concept the step reaches
         */
        public Step(final String concept, final String relation, final List<Filter> filters) {
            this(concept, relation, filters, null);
        }
    }

    /**
     * A filter: the attribute equals the value.
     *
     * @param attribute the attribute's name
     * @param value     the value, sent as a parameter
     */
    public record Filter(String attribute, Object value) {
        /** Checks the filter. */
        public Filter {
            Objects.requireNonNull(attribute, "attribute");
            Objects.requireNonNull(value, "value");
        }
    }

    private final List<Step> steps;
    private final List<String> selected;

    private SemanticQuery(final List<Step> steps, final List<String> selected) {
        this.steps = List.copyOf(steps);
        this.selected = List.copyOf(selected);
    }

    /**
     * @param concept the name of the concept the query starts at
     * @return a query of every instance of the concept
     */
    public static SemanticQuery from(final String concept) {
        return new SemanticQuery(List.of(new Step(Objects.requireNonNull(concept, "concept"), null, List.of())),
                List.of());
    }

    /**
     * @param attribute an attribute of the concept the query has reached
     * @param value     the value it must equal
     * @return the query with the filter
     */
    public SemanticQuery where(final String attribute, final Object value) {
        final List<Step> next = new ArrayList<>(this.steps);
        final Step last = next.removeLast();
        final List<Filter> filters = new ArrayList<>(last.filters());
        filters.add(new Filter(attribute, value));
        next.add(new Step(last.concept(), last.relation(), filters, last.length()));
        return new SemanticQuery(next, this.selected);
    }

    /**
     * @param relation a relationship of the concept the query has reached
     * @return the query that continues at the relationship's targets
     */
    public SemanticQuery follow(final String relation) {
        final List<Step> next = new ArrayList<>(this.steps);
        next.add(new Step(null, Objects.requireNonNull(relation, "relation"), List.of()));
        return new SemanticQuery(next, this.selected);
    }

    /**
     * @param relation a relationship of the concept the query has reached
     * @param length   the number of steps to follow it
     * @return the query that continues at the identities it reaches within that length
     */
    public SemanticQuery follow(final String relation, final PathLength length) {
        final List<Step> next = new ArrayList<>(this.steps);
        next.add(new Step(null, Objects.requireNonNull(relation, "relation"), List.of(),
                Objects.requireNonNull(length, "length")));
        return new SemanticQuery(next, this.selected);
    }

    /**
     * @param attributes attributes of the concept the query ends at; its identity and every attribute when none
     * @return the query that selects them
     */
    public SemanticQuery select(final String... attributes) {
        return new SemanticQuery(this.steps, List.of(attributes));
    }

    /** @return the steps of the path */
    public List<Step> steps() {
        return this.steps;
    }

    /** @return the selected attributes; empty for the identity and every attribute */
    public List<String> selected() {
        return this.selected;
    }
}

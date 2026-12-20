package net.skycomposer.semanticgraph.model;

import java.util.Locale;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;

/**
 * The names of the generated tables, columns, vertex labels, and edge labels (ADR-5, ADR-7): snake case in SQL, the
 * concept's name as vertex label, and upper snake case as edge label.
 */
public final class Names {
    /** The column of a link table that holds the source's identity. */
    public static final String SOURCE_COLUMN = "source_id";
    /** The column of a link table that holds the target's identity. */
    public static final String TARGET_COLUMN = "target_id";

    private Names() {
    }

    /**
     * @param name a name in camel case, such as {@code CustomerOrder} or {@code fullName}
     * @return the name in snake case, such as {@code customer_order} or {@code full_name}
     */
    public static String snake(final String name) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                final boolean afterLower = i > 0 && !Character.isUpperCase(name.charAt(i - 1))
                        && name.charAt(i - 1) != '_';
                final boolean endOfAcronym = i > 0 && Character.isUpperCase(name.charAt(i - 1))
                        && i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1));
                if (afterLower || endOfAcronym) {
                    out.append('_');
                }
                out.append(Character.toLowerCase(c));
            } else if (c == '-' || c == ' ' || c == '.') {
                out.append('_');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * @param concept a stored concept
     * @return its table
     */
    public static String table(final Concept concept) {
        return snake(concept.name());
    }

    /**
     * The mark of a deleted aggregate's row, its tombstone: null while it lives (keep-a-deleted-aggregate-as-a-tombstone,
     * schema generation 3).
     */
    public static final String DELETED_AT_COLUMN = "deleted_at";

    /**
     * @param concept a concept
     * @return whether its table keeps a deleted aggregate as a tombstone: an aggregate with asynchronous writes and a
     *         version, whose stale saves its version guard refuses
     */
    public static boolean keepsTombstones(final Concept concept) {
        return concept.kind() == ConceptKind.AGGREGATE && concept.asynchronousWrites() && !concept.appendOnly()
                && concept.versionAttribute().isPresent();
    }

    /** The columns of an event table after the aggregate's identity, in order (`record-the-domain-events-of-every-aggregate`). */
    public static final String AGGREGATE_VERSION_COLUMN = "aggregate_version";
    /** The event's place in its change, from 1. */
    public static final String SEQUENCE_COLUMN = "sequence";
    /** The event's name in the semantic model. */
    public static final String EVENT_TYPE_COLUMN = "event_type";
    /** The version of the event's type. */
    public static final String EVENT_VERSION_COLUMN = "event_version";
    /** The client's recording time. */
    public static final String RECORDED_AT_COLUMN = "recorded_at";
    /** The client's login. */
    public static final String RECORDED_BY_COLUMN = "recorded_by";
    /** The event's fields. */
    public static final String PAYLOAD_COLUMN = "payload";

    /**
     * @param aggregate an aggregate with domain events
     * @return its append-only event table
     */
    public static String eventTable(final Concept aggregate) {
        return table(aggregate) + "_event";
    }

    /**
     * @param attribute an attribute or identity
     * @return its column
     */
    public static String column(final Attribute attribute) {
        return snake(attribute.name());
    }

    /**
     * @param relation a relationship to at most one stored target
     * @return the column of its source's table that holds the target's identity
     */
    public static String referenceColumn(final Relationship relation) {
        return snake(relation.name()) + "_id";
    }

    /**
     * @param relation a relationship to a value object
     * @return the JSON column of its source's table that holds the value object
     */
    public static String valueColumn(final Relationship relation) {
        return snake(relation.name());
    }

    /**
     * @param source   the source of a relationship to many stored targets
     * @param relation the relationship
     * @return its link table
     */
    public static String linkTable(final Concept source, final Relationship relation) {
        return table(source) + "_" + snake(relation.name());
    }

    /**
     * @param concept a stored concept
     * @return its vertex label
     */
    public static String vertexLabel(final Concept concept) {
        return concept.name();
    }

    /**
     * @param relation a relationship between stored concepts
     * @return its edge label
     */
    public static String edgeLabel(final Relationship relation) {
        return snake(relation.name()).toUpperCase(Locale.ROOT);
    }
}

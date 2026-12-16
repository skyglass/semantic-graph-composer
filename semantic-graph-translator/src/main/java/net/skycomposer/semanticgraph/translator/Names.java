package net.skycomposer.semanticgraph.translator;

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

package net.skycomposer.semanticgraph.gateway.research;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.Relationship;

/**
 * Translates a graph pattern into one PostgreSQL statement over the relational schema: each fixed step a join through
 * the link table or the reference column, each step of any length a recursive common table expression, and the
 * selected attributes of the last concept as a set. Two forms of the recursion are compared:
 * <ul>
 * <li>{@link Form#REACHED_SET}: {@code UNION} keeps the set of identities reached, so each identity is expanded once and
 * a cycle ends the recursion; a bounded step keeps the set of identities reached at each depth;</li>
 * <li>{@link Form#PATHS}: {@code UNION ALL} with the {@code CYCLE} clause (PostgreSQL 14 and later) walks every path
 * without a repeated identity, the way a graph engine enumerates matches before {@code DISTINCT}.</li>
 * </ul>
 * Only standard SQL:1999 recursion and joins: the same shape fits every database whose dialect has
 * {@code WITH RECURSIVE}; the {@code CYCLE} clause is SQL:2016 and not everywhere.
 */
final class RecursiveSql {
    /** The form of the recursion. */
    enum Form {
        /** The set of reached identities, expanded once each. */
        REACHED_SET,
        /** Every path without a repeated identity. */
        PATHS
    }

    /**
     * @param sql        the statement, with positional parameters
     * @param parameters the parameters in order
     */
    record Statement(String sql, List<Object> parameters) {
    }

    private final String schema;

    RecursiveSql(final String schema) {
        this.schema = schema;
    }

    Statement translate(final GraphPattern pattern, final Form form) {
        final List<String> ctes = new ArrayList<>();
        final List<Object> parameters = new ArrayList<>();
        final Concept start = pattern.start();
        final StringBuilder seed = new StringBuilder("SELECT s." + q(Names.column(start.identity())) + " AS id FROM "
                + table(start) + " s");
        final List<String> conditions = new ArrayList<>();
        for (final Map.Entry<String, Object> filter : pattern.filters().entrySet()) {
            conditions.add("s." + q(Names.column(start.attribute(filter.getKey()).orElseThrow())) + " = ?");
            parameters.add(filter.getValue());
        }
        if (!conditions.isEmpty()) {
            seed.append(" WHERE ").append(String.join(" AND ", conditions));
        }
        ctes.add("n0(id) AS (" + seed + ")");
        Concept current = start;
        boolean recursive = false;
        for (int i = 0; i < pattern.steps().size(); i++) {
            final GraphPattern.Step step = pattern.steps().get(i);
            final String edges = edges(current, step.relation());
            final String previous = "n" + i;
            final String next = "n" + (i + 1);
            if (step.minimum() != 1) {
                throw new SubsetRefusal("A path of the subset starts at one hop: *" + step.minimum()
                        + ".. counts different ends under path and set semantics.");
            }
            if (step.fixed()) {
                ctes.add(next + "(id) AS (SELECT DISTINCT e.target_id FROM " + edges + " e JOIN " + previous
                        + " p ON e.source_id = p.id)");
            } else {
                recursive = true;
                final String reach = "r" + (i + 1);
                ctes.add(switch (form) {
                    case REACHED_SET -> reachedSet(reach, previous, edges, step.maximum());
                    case PATHS -> paths(reach, previous, edges, step.maximum());
                });
                ctes.add(next + "(id) AS (SELECT DISTINCT id FROM " + reach + ")");
            }
            current = step.target();
        }
        final Concept last = pattern.last();
        final List<String> columns = new ArrayList<>();
        for (final String selected : pattern.selected()) {
            final Attribute attribute = last.attribute(selected).orElseThrow();
            columns.add("t." + q(Names.column(attribute)) + " AS " + q(attribute.name()));
        }
        final String end = "n" + pattern.steps().size();
        final String sql = "WITH " + (recursive ? "RECURSIVE " : "") + String.join(",\n", ctes) + "\nSELECT DISTINCT "
                + String.join(", ", columns) + " FROM " + table(last) + " t JOIN " + end + " ON t."
                + q(Names.column(last.identity())) + " = " + end + ".id"
                + (Names.keepsTombstones(last) ? " WHERE t." + q(Names.DELETED_AT_COLUMN) + " IS NULL" : "");
        return new Statement(sql, parameters);
    }

    private static String reachedSet(final String reach, final String previous, final String edges,
            final Integer maximum) {
        if (maximum == null) {
            return reach + "(id) AS (SELECT e.target_id FROM " + edges + " e JOIN " + previous
                    + " p ON e.source_id = p.id UNION SELECT e.target_id FROM " + edges + " e JOIN " + reach
                    + " r ON e.source_id = r.id)";
        }
        return reach + "(id, depth) AS (SELECT e.target_id, 1 FROM " + edges + " e JOIN " + previous
                + " p ON e.source_id = p.id UNION SELECT e.target_id, r.depth + 1 FROM " + edges + " e JOIN " + reach
                + " r ON e.source_id = r.id WHERE r.depth < " + maximum + ")";
    }

    private static String paths(final String reach, final String previous, final String edges, final Integer maximum) {
        return reach + "(id, depth) AS (SELECT e.target_id, 1 FROM " + edges + " e JOIN " + previous
                + " p ON e.source_id = p.id UNION ALL SELECT e.target_id, r.depth + 1 FROM " + edges + " e JOIN "
                + reach + " r ON e.source_id = r.id" + (maximum == null ? "" : " WHERE r.depth < " + maximum)
                + ") CYCLE id SET is_cycle USING path";
    }

    /** The relationship as a relation of (source_id, target_id): its link table, or its reference column. */
    private String edges(final Concept source, final Relationship relation) {
        if (relation.cardinality() == Cardinality.MANY) {
            return "(SELECT " + q(Names.SOURCE_COLUMN) + " AS source_id, " + q(Names.TARGET_COLUMN)
                    + " AS target_id FROM " + this.schema + "." + q(Names.linkTable(source, relation)) + ")";
        }
        final String reference = q(Names.referenceColumn(relation));
        return "(SELECT " + q(Names.column(source.identity())) + " AS source_id, " + reference + " AS target_id FROM "
                + table(source) + " WHERE " + reference + " IS NOT NULL)";
    }

    private String table(final Concept concept) {
        return this.schema + "." + q(Names.table(concept));
    }

    private static String q(final String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }
}

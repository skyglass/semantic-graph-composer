package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.model.query.QueryPath;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;

/**
 * Translates a semantic query into SQL over the relational schema (ADR-8): every relationship it follows is a join, over
 * the reference column or through the link table, every filter a parameter, and the result columns are named after the
 * selected attributes. A step of more than one is a recursive query that keeps the set of identities it reached, each
 * expanded once, so a cycle ends it (follow-transitive-relationships-with-recursive-sql).
 */
public final class SqlQueryTranslator {
    private final SemanticModel model;
    private final SqlDialect dialect;
    private final int generation;

    /**
     * @param model   the semantic model
     * @param dialect the SQL dialect
     */
    public SqlQueryTranslator(final SemanticModel model, final SqlDialect dialect) {
        this(model, dialect, SqlDatabase.SCHEMA_GENERATION);
    }

    /**
     * @param model      the semantic model
     * @param dialect    the SQL dialect
     * @param generation the schema generation of the tables it reads
     */
    public SqlQueryTranslator(final SemanticModel model, final SqlDialect dialect, final int generation) {
        this.model = model;
        this.dialect = dialect;
        this.generation = generation;
    }

    /**
     * @param query a semantic query
     * @return its SQL with positional parameters
     */
    // [impl -> dsn~one-semantic-query-two-translations~1]
    public SqlQuery translate(final SemanticQuery query) {
        final QueryPath path = QueryPath.resolve(this.model, query);
        final List<QueryPath.ResolvedStep> steps = path.steps();
        if (steps.stream().anyMatch(step -> !step.length().isOne())) {
            return recursive(path);
        }
        final StringBuilder from = new StringBuilder(q(Names.table(steps.getFirst().concept())) + " t0");
        final List<String> conditions = new ArrayList<>();
        final List<Object> parameters = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            final QueryPath.ResolvedStep step = steps.get(i);
            if (i > 0) {
                join(from, steps.get(i - 1), step, i);
            }
            for (final QueryPath.ResolvedFilter filter : step.filters()) {
                conditions.add("t" + i + "." + q(Names.column(filter.attribute())) + " = ?");
                parameters.add(filter.value());
            }
        }
        final int last = steps.size() - 1;
        // A deleted aggregate is left out as what the query asks for; a reference into one is still followed, so a
        // history through a deleted aggregate stays whole (keep-a-deleted-aggregate-as-a-tombstone, D6).
        if (this.generation >= SqlDatabase.TOMBSTONES_GENERATION && Names.keepsTombstones(steps.get(last).concept())) {
            conditions.add("t" + last + "." + q(Names.DELETED_AT_COLUMN) + " IS NULL");
        }
        final List<String> columns = new ArrayList<>();
        for (final Attribute attribute : path.selected()) {
            columns.add("t" + last + "." + q(Names.column(attribute)) + " AS " + q(attribute.name()));
        }
        return new SqlQuery("SELECT DISTINCT " + String.join(", ", columns) + "\nFROM " + from
                + (conditions.isEmpty() ? "" : "\nWHERE " + String.join("\nAND ", conditions)), parameters);
    }

    private void join(final StringBuilder from, final QueryPath.ResolvedStep previous,
            final QueryPath.ResolvedStep step, final int i) {
        final var relation = step.via();
        final String source = "t" + (i - 1);
        final String target = "t" + i;
        final String targetTable = q(Names.table(step.concept()));
        final String targetId = q(Names.column(step.concept().identity()));
        if (relation.cardinality() == Cardinality.MANY) {
            final String link = "l" + i;
            from.append("\nJOIN ").append(q(Names.linkTable(previous.concept(), relation))).append(' ').append(link)
                    .append(" ON ").append(link).append('.').append(q(Names.SOURCE_COLUMN)).append(" = ").append(source)
                    .append('.').append(q(Names.column(previous.concept().identity())))
                    .append("\nJOIN ").append(targetTable).append(' ').append(target).append(" ON ").append(target)
                    .append('.').append(targetId).append(" = ").append(link).append('.').append(q(Names.TARGET_COLUMN));
        } else {
            from.append("\nJOIN ").append(targetTable).append(' ').append(target).append(" ON ").append(target)
                    .append('.').append(targetId).append(" = ").append(source).append('.')
                    .append(q(Names.referenceColumn(relation)));
        }
    }

    /**
     * Every step as a common table expression of the identities it reaches: the start's filtered identities, a step of
     * one through the link table or the reference column, and a longer step as the reached set ({@code UNION}), with
     * its depth when it has a maximum.
     */
    // [impl -> dsn~one-semantic-query-two-translations~1]
    private SqlQuery recursive(final QueryPath path) {
        final List<QueryPath.ResolvedStep> steps = path.steps();
        final List<String> ctes = new ArrayList<>();
        final List<Object> parameters = new ArrayList<>();
        final QueryPath.ResolvedStep start = steps.getFirst();
        ctes.add("n0(id) AS (SELECT s." + q(Names.column(start.concept().identity())) + " FROM "
                + q(Names.table(start.concept())) + " s" + filters(start, "s", parameters) + ")");
        for (int i = 1; i < steps.size(); i++) {
            final QueryPath.ResolvedStep step = steps.get(i);
            final String edges = edges(steps.get(i - 1).concept(), step.via());
            final String previous = "n" + (i - 1);
            final String reached;
            if (step.length().isOne()) {
                reached = "SELECT e.target_id FROM " + edges + " e JOIN " + previous + " p ON e.source_id = p.id";
            } else {
                final String reach = "r" + i;
                ctes.add(reachedSet(reach, previous, edges, step.length().maximum()));
                reached = "SELECT id FROM " + reach;
            }
            final Concept concept = step.concept();
            ctes.add("n" + i + "(id) AS (" + (step.filters().isEmpty() ? "SELECT DISTINCT * FROM (" + reached + ") x"
                    : "SELECT s." + q(Names.column(concept.identity())) + " FROM " + q(Names.table(concept))
                            + " s JOIN (" + reached + ") x ON s." + q(Names.column(concept.identity())) + " = x.id"
                            + filters(step, "s", parameters)) + ")");
        }
        final int last = steps.size() - 1;
        final Concept end = steps.get(last).concept();
        final List<String> columns = new ArrayList<>();
        for (final Attribute attribute : path.selected()) {
            columns.add("t." + q(Names.column(attribute)) + " AS " + q(attribute.name()));
        }
        // A path continues through a deleted aggregate; a deleted aggregate is left out of the answer (D6).
        final boolean tombstones = this.generation >= SqlDatabase.TOMBSTONES_GENERATION && Names.keepsTombstones(end);
        return new SqlQuery("WITH RECURSIVE " + String.join(",\n", ctes) + "\nSELECT DISTINCT "
                + String.join(", ", columns) + " FROM " + q(Names.table(end)) + " t JOIN n" + last + " ON t."
                + q(Names.column(end.identity())) + " = n" + last + ".id"
                + (tombstones ? " WHERE t." + q(Names.DELETED_AT_COLUMN) + " IS NULL" : ""), parameters);
    }

    private String filters(final QueryPath.ResolvedStep step, final String alias, final List<Object> parameters) {
        final List<String> conditions = new ArrayList<>();
        for (final QueryPath.ResolvedFilter filter : step.filters()) {
            conditions.add(alias + "." + q(Names.column(filter.attribute())) + " = ?");
            parameters.add(filter.value());
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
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

    /** The relationship as pairs of (source_id, target_id), both ways for a symmetric one. */
    private String edges(final Concept source, final Relationship relation) {
        final String forward;
        final String backward;
        if (relation.cardinality() == Cardinality.MANY) {
            final String link = q(Names.linkTable(source, relation));
            forward = "SELECT " + q(Names.SOURCE_COLUMN) + " AS source_id, " + q(Names.TARGET_COLUMN)
                    + " AS target_id FROM " + link;
            backward = "SELECT " + q(Names.TARGET_COLUMN) + " AS source_id, " + q(Names.SOURCE_COLUMN)
                    + " AS target_id FROM " + link;
        } else {
            final String reference = q(Names.referenceColumn(relation));
            final String identity = q(Names.column(source.identity()));
            final String table = q(Names.table(source));
            forward = "SELECT " + identity + " AS source_id, " + reference + " AS target_id FROM " + table + " WHERE "
                    + reference + " IS NOT NULL";
            backward = "SELECT " + reference + " AS source_id, " + identity + " AS target_id FROM " + table + " WHERE "
                    + reference + " IS NOT NULL";
        }
        return "(" + forward + (relation.symmetric() ? " UNION ALL " + backward : "") + ")";
    }

    private String q(final String identifier) {
        return this.dialect.quote(identifier);
    }
}

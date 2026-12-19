package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Attribute;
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
 * selected attributes. A transitive relationship holds along chains of any length, which the graph answers; its SQL
 * translation is refused.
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
        if (relation.transitive()) {
            throw QueryPath.refusal("E-SGR-TRN-5", "The relationship " + previous.concept().name() + "."
                    + relation.name() + " is transitive, and SQL follows it only one step.",
                    "Query it through the graph (toCypher or toGraphSql), which follows chains of any length.");
        }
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

    private String q(final String identifier) {
        return this.dialect.quote(identifier);
    }
}

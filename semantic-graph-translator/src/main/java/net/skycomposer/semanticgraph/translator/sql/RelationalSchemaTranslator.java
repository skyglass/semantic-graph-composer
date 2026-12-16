package net.skycomposer.semanticgraph.translator.sql;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.translator.Names;

/**
 * Translates a semantic model into the DDL of its relational schema (ADR-5):
 * <ul>
 * <li>an aggregate or entity is a table keyed by its identity, with a column per attribute;</li>
 * <li>a relationship to at most one aggregate or entity is a reference column holding the target's identity, with an
 * index; to many, a link table of {@code source_id} and {@code target_id};</li>
 * <li>a relationship to a value object is a JSON column of the owner;</li>
 * <li>no foreign key constrains a reference: aggregates refer to each other by identity only (ADR-6).</li>
 * </ul>
 * Every statement can run again without effect ({@code IF NOT EXISTS}).
 */
public final class RelationalSchemaTranslator {
    private final SqlDialect dialect;
    private final Optional<String> schema;

    /**
     * @param dialect the SQL dialect
     * @param schema  the schema of the tables; the connection's search path when empty
     */
    public RelationalSchemaTranslator(final SqlDialect dialect, final Optional<String> schema) {
        this.dialect = dialect;
        this.schema = schema;
    }

    /**
     * @param model a valid semantic model
     * @return the statements that create its tables and indexes, in order
     */
    // [impl -> dsn~concepts-mapped-to-tables-and-link-tables~1]
    // [impl -> dsn~references-between-aggregates-by-identity-only~1]
    public List<String> translate(final SemanticModel model) {
        final List<String> statements = new ArrayList<>();
        for (final Concept concept : model.concepts()) {
            if (concept.stored()) {
                table(model, concept, statements);
            }
        }
        return List.copyOf(statements);
    }

    private void table(final SemanticModel model, final Concept concept, final List<String> statements) {
        final String table = Names.table(concept);
        final List<String> columns = new ArrayList<>();
        final List<String> indexes = new ArrayList<>();
        final List<String> links = new ArrayList<>();
        columns.add(q(Names.column(concept.identity())) + " " + type(concept.identity()) + " PRIMARY KEY");
        for (final Attribute attribute : concept.attributes()) {
            columns.add(q(Names.column(attribute)) + " " + type(attribute) + (attribute.required() ? " NOT NULL" : ""));
        }
        for (final Relationship relation : concept.relations()) {
            final Concept target = model.requireConcept(relation.target());
            final String notNull = relation.cardinality() == Cardinality.ONE ? " NOT NULL" : "";
            if (target.kind() == ConceptKind.VALUE_OBJECT) {
                columns.add(q(Names.valueColumn(relation)) + " " + this.dialect.columnType(Datatype.JSON) + notNull);
            } else if (relation.cardinality() == Cardinality.MANY) {
                links.addAll(linkTable(concept, relation, target));
            } else {
                final String column = Names.referenceColumn(relation);
                columns.add(q(column) + " " + type(target.identity()) + notNull);
                indexes.add(index(table, column));
            }
        }
        statements.add("CREATE TABLE IF NOT EXISTS " + qualified(table) + " (\n    " + String.join(",\n    ", columns)
                + "\n)");
        statements.addAll(indexes);
        statements.addAll(links);
    }

    private List<String> linkTable(final Concept source, final Relationship relation, final Concept target) {
        final String link = Names.linkTable(source, relation);
        return List.of("CREATE TABLE IF NOT EXISTS " + qualified(link) + " (\n    " + q(Names.SOURCE_COLUMN) + " "
                + type(source.identity()) + " NOT NULL,\n    " + q(Names.TARGET_COLUMN) + " " + type(target.identity())
                + " NOT NULL,\n    PRIMARY KEY (" + q(Names.SOURCE_COLUMN) + ", " + q(Names.TARGET_COLUMN) + ")\n)",
                index(link, Names.TARGET_COLUMN));
    }

    private String index(final String table, final String column) {
        return "CREATE INDEX IF NOT EXISTS " + q(table + "_" + column + "_idx") + " ON " + qualified(table) + " ("
                + q(column) + ")";
    }

    private String type(final Attribute attribute) {
        return this.dialect.columnType(attribute.type());
    }

    private String q(final String identifier) {
        return this.dialect.quote(identifier);
    }

    private String qualified(final String table) {
        return this.schema.map(name -> q(name) + ".").orElse("") + q(table);
    }
}

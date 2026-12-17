package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Link;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;

/**
 * Translates an aggregate of the semantic model into the PostgreSQL statements that save, find, and delete one of its
 * instances in the tables of the relational schema (ADR-33): every value a parameter.
 */
public final class AggregateStatementTranslator {
    private final SqlDialect dialect;
    private final Optional<String> schema;

    /**
     * @param dialect the dialect of the database
     * @param schema  the schema of the tables; the connection's search path when empty
     */
    public AggregateStatementTranslator(final SqlDialect dialect, final Optional<String> schema) {
        this.dialect = dialect;
        this.schema = schema;
    }

    /**
     * @param model   a valid semantic model
     * @param concept an aggregate of it
     * @return its statements
     */
    public AggregateStatements translate(final SemanticModel model, final Concept concept) {
        return translate(model, concept, Set.of());
    }

    /**
     * @param model   a valid semantic model
     * @param concept an aggregate of it
     * @param leftOut its attributes deprecated for removal that the client no longer uses, which no statement names
     * @return its statements
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    // [impl -> dsn~every-model-version-switches-without-a-pause~1]
    public AggregateStatements translate(final SemanticModel model, final Concept concept, final Set<String> leftOut) {
        final List<Column> columns = new ArrayList<>();
        columns.add(new Column(concept.identity().name(), Names.column(concept.identity()), false));
        for (final Attribute attribute : concept.attributes()) {
            if (!(attribute.deprecated() && leftOut.contains(attribute.name()))) {
                columns.add(new Column(attribute.name(), Names.column(attribute), false));
            }
        }
        final List<Link> links = new ArrayList<>();
        final List<String> unmapped = new ArrayList<>();
        for (final Relationship relation : concept.relations()) {
            final Concept target = model.requireConcept(relation.target());
            if (target.kind() == ConceptKind.VALUE_OBJECT) {
                unmapped.add(relation.name());
            } else if (relation.cardinality() == Cardinality.MANY) {
                final String link = qualified(Names.linkTable(concept, relation));
                links.add(new Link(relation.name(), "SELECT " + q(Names.TARGET_COLUMN) + " FROM " + link + " WHERE "
                        + q(Names.SOURCE_COLUMN) + " = ? ORDER BY " + q(Names.TARGET_COLUMN), "INSERT INTO " + link
                                + " (" + q(Names.SOURCE_COLUMN) + ", " + q(Names.TARGET_COLUMN) + ") VALUES (?, ?)",
                        "DELETE FROM " + link + " WHERE " + q(Names.SOURCE_COLUMN) + " = ?"));
            } else {
                columns.add(new Column(relation.name(), Names.referenceColumn(relation), true));
            }
        }
        final String table = qualified(Names.table(concept));
        final String identity = q(Names.column(concept.identity()));
        final Optional<String> version = concept.versionAttribute().map(Names::column);
        final String atVersion = version.map(column -> " AND " + q(column) + " = ?").orElse("");
        final String names = columns.stream().map(column -> q(column.name())).collect(Collectors.joining(", "));
        return new AggregateStatements(concept.name(), columns, version,
                "SELECT " + names + " FROM " + table + " WHERE " + identity + " = ?",
                "INSERT INTO " + table + " (" + names + ") VALUES ("
                        + columns.stream().map(column -> "?").collect(Collectors.joining(", ")) + ")",
                "UPDATE " + table + " SET " + columns.stream().skip(1).map(column -> q(column.name()) + " = ?")
                        .collect(Collectors.joining(", ")) + " WHERE " + identity + " = ?" + atVersion,
                "DELETE FROM " + table + " WHERE " + identity + " = ?" + atVersion, links, unmapped);
    }

    private String q(final String identifier) {
        return this.dialect.quote(identifier);
    }

    private String qualified(final String table) {
        return this.schema.map(name -> q(name) + "." + q(table)).orElse(q(table));
    }
}

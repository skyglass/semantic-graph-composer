package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddConcept;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddRelationship;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.ChangeValues;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.CopyValues;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.Deprecate;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.MakeOptional;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveRelationship;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;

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
    /** The version of an aggregate is 0 before its first save (ADR-35). */
    private static final String VERSION_DEFAULT = " NOT NULL DEFAULT 0";
    /**
     * A version added to a stored aggregate counts every row stored before as saved once, also those a client of an
     * earlier release inserts later, so the next save updates it instead of inserting it again (ADR-35).
     */
    private static final String ADDED_VERSION_DEFAULT = " NOT NULL DEFAULT 1";
    /** The schema generation that adds the event tables (ADR-38, ADR-39). */
    private static final int EVENT_TABLES = 2;
    /** The SQLSTATE of the refusal of an update or delete of an append-only aggregate's row (ADR-43). */
    public static final String APPEND_ONLY_SQLSTATE = "SGR08";
    /** The function of the triggers that refuse it. */
    private static final String APPEND_ONLY_FUNCTION = "semantic_graph_append_only";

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
        return translate(model, SqlDatabase.SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param generation the schema generation to write (ADR-39)
     * @return the statements that create its tables and indexes as that generation has them, in order
     */
    // [impl -> dsn~released-models-keep-their-schema-generation~1]
    public List<String> translate(final SemanticModel model, final int generation) {
        final List<String> statements = new ArrayList<>();
        for (final Concept concept : model.concepts()) {
            if (concept.stored()) {
                table(model, concept, statements, generation);
            }
        }
        for (final Concept concept : model.concepts()) {
            if (generation >= EVENT_TABLES && !model.eventsOf(concept.name()).isEmpty()) {
                statements.add(eventTable(concept));
            }
        }
        return List.copyOf(statements);
    }

    /**
     * @param model a valid semantic model
     * @return the columns of every table the model's schema has, by table, as {@link #translate} creates them
     */
    static Map<String, Set<String>> columns(final SemanticModel model) {
        final Map<String, Set<String>> tables = new TreeMap<>();
        for (final Concept concept : model.concepts()) {
            if (!concept.stored()) {
                continue;
            }
            final Set<String> columns = new TreeSet<>();
            columns.add(Names.column(concept.identity()));
            concept.attributes().forEach(attribute -> columns.add(Names.column(attribute)));
            for (final Relationship relation : concept.relations()) {
                final Concept target = model.requireConcept(relation.target());
                if (target.kind() == ConceptKind.VALUE_OBJECT) {
                    columns.add(Names.valueColumn(relation));
                } else if (relation.cardinality() == Cardinality.MANY) {
                    tables.put(Names.linkTable(concept, relation), new TreeSet<>(Set.of(Names.SOURCE_COLUMN,
                            Names.TARGET_COLUMN)));
                } else {
                    columns.add(Names.referenceColumn(relation));
                }
            }
            if (Names.keepsTombstones(concept)) {
                columns.add(Names.DELETED_AT_COLUMN);
            }
            tables.put(Names.table(concept), columns);
            if (!model.eventsOf(concept.name()).isEmpty()) {
                tables.put(Names.eventTable(concept), new TreeSet<>(Set.of(Names.column(concept.identity()),
                        Names.AGGREGATE_VERSION_COLUMN, Names.SEQUENCE_COLUMN, Names.EVENT_TYPE_COLUMN,
                        Names.EVENT_VERSION_COLUMN, Names.RECORDED_AT_COLUMN, Names.RECORDED_BY_COLUMN,
                        Names.PAYLOAD_COLUMN)));
            }
        }
        return tables;
    }

    /**
     * @param change a safe change of a released model
     * @return the statements that change the released model's tables into the compiled model's, in order
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public List<String> change(final ModelChange change) {
        return change(change, SqlDatabase.SCHEMA_GENERATION, SqlDatabase.SCHEMA_GENERATION);
    }

    /**
     * @param change   a safe change of a released model
     * @param released the schema generation of the released model's tables
     * @param next     the schema generation to write
     * @return the statements of the change, then those that bring the tables from the released generation to the next
     */
    // [impl -> dsn~released-models-keep-their-schema-generation~1]
    public List<String> change(final ModelChange change, final int released, final int next) {
        final List<String> statements = new ArrayList<>();
        for (final ModelChangeStep step : change.steps()) {
            final Concept concept = step.concept();
            if (!concept.stored()) {
                continue;
            }
            final String table = qualified(Names.table(concept));
            switch (step) {
                case AddConcept add -> table(change.next(), add.concept(), statements, next);
                case AddAttribute add -> {
                    statements.add("ALTER TABLE " + table + " ADD COLUMN IF NOT EXISTS "
                            + q(Names.column(add.attribute())) + " " + type(add.attribute())
                            + (isVersion(concept, add.attribute()) ? ADDED_VERSION_DEFAULT : ""));
                    if (add.attribute().enumerated()) {
                        statements.addAll(changeValues(concept, add.attribute()));
                    }
                }
                case ChangeValues values -> statements.addAll(changeValues(concept, values.attribute()));
                case AddRelationship add -> addRelation(change.next(), concept, add.relation(), statements);
                case MakeOptional optional -> statements.add("ALTER TABLE " + table + " ALTER COLUMN "
                        + q(Names.column(optional.attribute())) + " DROP NOT NULL");
                case Deprecate deprecate -> {
                    // The column stays until a later version removes the member.
                }
                case CopyValues copy -> statements.add("UPDATE " + table + " SET " + q(Names.column(copy.successor()))
                        + " = " + copied(copy) + " WHERE " + q(Names.column(copy.successor())) + " IS NULL");
                case RemoveAttribute remove -> statements.add("ALTER TABLE " + table + " DROP COLUMN IF EXISTS "
                        + q(Names.column(remove.attribute())));
                case RemoveRelationship remove -> statements.add(removeRelation(change.previous(), concept,
                        remove.relation()));
            }
        }
        for (final Concept concept : change.next().concepts()) {
            // A table the change did not create gets the tombstone's mark when the next generation has it and the
            // released one did not, or when its aggregate came to keep tombstones only now.
            final boolean created = change.steps().stream().anyMatch(step -> step instanceof AddConcept add
                    && add.concept().name().equals(concept.name()));
            final boolean hadMark = released >= SqlDatabase.TOMBSTONES_GENERATION && change.previous().concept(
                    concept.name()).filter(Names::keepsTombstones).isPresent();
            if (next >= SqlDatabase.TOMBSTONES_GENERATION && concept.stored() && Names.keepsTombstones(concept)
                    && !created && !hadMark) {
                statements.add("ALTER TABLE " + qualified(Names.table(concept)) + " ADD COLUMN IF NOT EXISTS "
                        + q(Names.DELETED_AT_COLUMN) + " " + this.dialect.columnType(Datatype.TIMESTAMP));
            }
        }
        for (final Concept concept : change.next().concepts()) {
            // A table the change did not create gets its version guard when the next generation creates the guards in
            // the migration and the released one did not, or when its aggregate came to need a guard only now.
            final boolean created = change.steps().stream().anyMatch(step -> step instanceof AddConcept add
                    && add.concept().name().equals(concept.name()));
            final boolean hadGuard = released >= SqlDatabase.GUARDS_GENERATION && change.previous().concept(
                    concept.name()).filter(Names::keepsTombstones).isPresent();
            if (next >= SqlDatabase.GUARDS_GENERATION && concept.stored() && !created && !hadGuard) {
                versionGuard(concept, next).ifPresent(statements::add);
            }
        }
        for (final Concept concept : change.next().concepts()) {
            final boolean hadTable = released >= EVENT_TABLES && !change.previous().eventsOf(concept.name()).isEmpty();
            if (next >= EVENT_TABLES && !change.next().eventsOf(concept.name()).isEmpty() && !hadTable) {
                statements.add(eventTable(concept));
            }
        }
        return List.copyOf(statements);
    }

    /**
     * Replaces the check of an attribute's allowed values. The database validates the stored rows against the new
     * check, so the migration fails (SQLSTATE 23514) while a row still holds a removed value, and changes nothing.
     */
    // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
    private List<String> changeValues(final Concept concept, final Attribute attribute) {
        final String table = Names.table(concept);
        final String check = q(valuesCheck(table, attribute));
        final List<String> statements = new ArrayList<>(List.of("ALTER TABLE " + qualified(table)
                + " DROP CONSTRAINT IF EXISTS " + check));
        if (attribute.enumerated()) {
            statements.add("ALTER TABLE " + qualified(table) + " ADD CONSTRAINT " + check + " "
                    + valuesCondition(attribute));
        }
        return statements;
    }

    /**
     * @param table     the table of a concept
     * @param attribute an attribute with allowed values
     * @return the name of the check of its values: {@code <table>_<column>_values}
     */
    public static String valuesCheck(final String table, final Attribute attribute) {
        return table + "_" + Names.column(attribute) + "_values";
    }

    // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
    private String valuesCondition(final Attribute attribute) {
        return "CHECK (" + q(Names.column(attribute)) + " IN (" + String.join(", ", attribute.values().stream()
                .map(value -> "'" + value.replace("'", "''") + "'").toList()) + "))";
    }

    private String copied(final CopyValues copy) {
        final String column = q(Names.column(copy.from()));
        return copy.from().type() == copy.successor().type() ? column
                : "CAST(" + column + " AS " + type(copy.successor()) + ")";
    }

    private void addRelation(final SemanticModel model, final Concept concept, final Relationship relation,
            final List<String> statements) {
        final Concept target = model.requireConcept(relation.target());
        final String table = Names.table(concept);
        if (target.kind() == ConceptKind.VALUE_OBJECT) {
            statements.add("ALTER TABLE " + qualified(table) + " ADD COLUMN IF NOT EXISTS "
                    + q(Names.valueColumn(relation)) + " " + this.dialect.columnType(Datatype.JSON));
        } else if (relation.cardinality() == Cardinality.MANY) {
            statements.addAll(linkTable(concept, relation, target));
        } else {
            final String column = Names.referenceColumn(relation);
            statements.add("ALTER TABLE " + qualified(table) + " ADD COLUMN IF NOT EXISTS " + q(column) + " "
                    + type(target.identity()));
            statements.add(index(table, column));
        }
    }

    private String removeRelation(final SemanticModel model, final Concept concept, final Relationship relation) {
        final Concept target = model.requireConcept(relation.target());
        if (target.kind() != ConceptKind.VALUE_OBJECT && relation.cardinality() == Cardinality.MANY) {
            return "DROP TABLE IF EXISTS " + qualified(Names.linkTable(concept, relation));
        }
        final String column = target.kind() == ConceptKind.VALUE_OBJECT ? Names.valueColumn(relation)
                : Names.referenceColumn(relation);
        return "ALTER TABLE " + qualified(Names.table(concept)) + " DROP COLUMN IF EXISTS " + q(column);
    }

    private void table(final SemanticModel model, final Concept concept, final List<String> statements,
            final int generation) {
        final String table = Names.table(concept);
        final List<String> columns = new ArrayList<>();
        final List<String> indexes = new ArrayList<>();
        final List<String> links = new ArrayList<>();
        columns.add(q(Names.column(concept.identity())) + " " + type(concept.identity()) + " PRIMARY KEY");
        for (final Attribute attribute : concept.attributes()) {
            columns.add(q(Names.column(attribute)) + " " + type(attribute) + (isVersion(concept, attribute)
                    ? VERSION_DEFAULT : attribute.required() ? " NOT NULL" : ""));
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
        for (final Attribute attribute : concept.attributes()) {
            if (attribute.enumerated()) {
                columns.add("CONSTRAINT " + q(valuesCheck(table, attribute)) + " " + valuesCondition(attribute));
            }
        }
        if (generation >= SqlDatabase.TOMBSTONES_GENERATION && Names.keepsTombstones(concept)) {
            columns.add(q(Names.DELETED_AT_COLUMN) + " " + this.dialect.columnType(Datatype.TIMESTAMP));
        }
        statements.add("CREATE TABLE IF NOT EXISTS " + qualified(table) + " (\n    " + String.join(",\n    ", columns)
                + "\n)");
        statements.addAll(indexes);
        statements.addAll(links);
        if (generation >= SqlDatabase.GUARDS_GENERATION) {
            versionGuard(concept, generation).ifPresent(statements::add);
        }
        if (concept.appendOnly()) {
            statements.add(appendOnlyFunction());
            for (final String own : appendOnlyTables(model, concept)) {
                statements.add(appendOnlyTrigger(own));
            }
        }
    }

    /**
     * @param model a valid semantic model
     * @param login the application's login, which does not own the tables
     * @return the statements that leave it only inserts and reads of every table of an append-only aggregate: the
     *         revoke binds, since a DBA usually grants a client every change of the tables of its schema (ADR-43)
     */
    // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    public List<String> appendOnlyGrants(final SemanticModel model, final String login) {
        final List<String> statements = new ArrayList<>();
        for (final Concept concept : model.concepts()) {
            if (concept.stored() && concept.appendOnly()) {
                for (final String table : appendOnlyTables(model, concept)) {
                    statements.add("REVOKE UPDATE, DELETE, TRUNCATE ON " + qualified(table) + " FROM " + q(login));
                    statements.add("GRANT SELECT, INSERT ON " + qualified(table) + " TO " + q(login));
                }
            }
        }
        return List.copyOf(statements);
    }

    /** @return the table of an append-only aggregate and the link tables of its relationships to many */
    private static List<String> appendOnlyTables(final SemanticModel model, final Concept concept) {
        final List<String> tables = new ArrayList<>(List.of(Names.table(concept)));
        for (final Relationship relation : concept.relations()) {
            if (relation.cardinality() == Cardinality.MANY
                    && model.requireConcept(relation.target()).kind() != ConceptKind.VALUE_OBJECT) {
                tables.add(Names.linkTable(concept, relation));
            }
        }
        return tables;
    }

    /**
     * The function of the trigger that refuses every update and delete of an append-only aggregate's rows, for every
     * login, also one that writes past the library (ADR-43).
     */
    // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    private String appendOnlyFunction() {
        return "CREATE OR REPLACE FUNCTION " + qualifiedFunction(APPEND_ONLY_FUNCTION) + "() RETURNS trigger "
                + "LANGUAGE plpgsql AS $function$\n"
                + "BEGIN\n"
                + "    RAISE EXCEPTION 'E-SGR-SQL-9: The rows of % are append-only, and % changes none of them. Record a "
                + "new aggregate that names the one it corrects.', TG_TABLE_NAME, TG_OP USING ERRCODE = '"
                + APPEND_ONLY_SQLSTATE + "';\n"
                + "END\n"
                + "$function$";
    }

    private String appendOnlyTrigger(final String table) {
        return "CREATE OR REPLACE TRIGGER " + q(table + "_append_only") + " BEFORE UPDATE OR DELETE ON "
                + qualified(table) + " FOR EACH ROW EXECUTE FUNCTION " + qualifiedFunction(APPEND_ONLY_FUNCTION)
                + "()";
    }

    /** The version guard of an aggregate with asynchronous writes, as the repositories created it before (ADR-36). */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    private Optional<String> versionGuard(final Concept concept, final int generation) {
        return new AggregateStatementTranslator(this.dialect, this.schema).versionGuard(concept, generation);
    }

    private String qualifiedFunction(final String function) {
        return this.schema.map(name -> q(name) + ".").orElse("") + function;
    }

    /**
     * The append-only event table of an aggregate with domain events: one row per event, identified by the aggregate's
     * identity, the version its change writes, and the event's sequence in the change, so a second row of the same
     * event refuses its whole transaction.
     */
    // [impl -> dsn~events-recorded-with-their-change~1]
    private String eventTable(final Concept concept) {
        return "CREATE TABLE IF NOT EXISTS " + qualified(Names.eventTable(concept)) + " (\n    "
                + q(Names.column(concept.identity())) + " " + type(concept.identity()) + " NOT NULL,\n    "
                + q(Names.AGGREGATE_VERSION_COLUMN) + " " + this.dialect.columnType(Datatype.BIGINT) + " NOT NULL,\n    "
                + q(Names.SEQUENCE_COLUMN) + " " + this.dialect.columnType(Datatype.INTEGER) + " NOT NULL,\n    "
                + q(Names.EVENT_TYPE_COLUMN) + " " + this.dialect.columnType(Datatype.TEXT) + " NOT NULL,\n    "
                + q(Names.EVENT_VERSION_COLUMN) + " " + this.dialect.columnType(Datatype.INTEGER) + " NOT NULL,\n    "
                + q(Names.RECORDED_AT_COLUMN) + " " + this.dialect.columnType(Datatype.TIMESTAMP) + " NOT NULL,\n    "
                + q(Names.RECORDED_BY_COLUMN) + " " + this.dialect.columnType(Datatype.TEXT) + " NOT NULL,\n    "
                + q(Names.PAYLOAD_COLUMN) + " " + this.dialect.columnType(Datatype.JSON) + " NOT NULL,\n    PRIMARY KEY ("
                + q(Names.column(concept.identity())) + ", " + q(Names.AGGREGATE_VERSION_COLUMN) + ", "
                + q(Names.SEQUENCE_COLUMN) + ")\n)";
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

    private static boolean isVersion(final Concept concept, final Attribute attribute) {
        return attribute.name().equals(concept.version());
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

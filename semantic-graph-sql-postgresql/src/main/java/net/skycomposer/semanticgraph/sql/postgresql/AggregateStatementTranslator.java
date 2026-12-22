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
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;

/**
 * Translates an aggregate of the semantic model into the PostgreSQL statements that save, find, and delete one of its
 * instances in the tables of the relational schema (ADR-33): every value a parameter.
 */
public final class AggregateStatementTranslator {
    /**
     * The SQLSTATE of the version guard's refusal, of a class PostgreSQL does not use, which the gateway keeps with the
     * dead letter and {@code SHOW GATEWAY OUTCOME} answers without the message.
     */
    public static final String GUARD_SQLSTATE = "SGR06";
    /**
     * The SQLSTATE of the version guard's refusal of a write of a deleted aggregate's tombstone, or of an insert of its
     * identity (keep-a-deleted-aggregate-as-a-tombstone).
     */
    public static final String DELETED_SQLSTATE = "SGR07";
    /**
     * The trigger function of every version guard of a schema; a new behavior gets a new name. Its own SQLSTATE is no
     * new behavior for a client of an earlier release, whose message stays the same, so the function keeps its name
     * and is replaced in place: a new name would leave the earlier trigger on the table during a rollout.
     */
    static final String GUARD_FUNCTION = "semantic_graph_version_guard_1";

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
        return translate(model, concept, leftOut, SqlDatabase.SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param concept    an aggregate of it
     * @param leftOut    its attributes deprecated for removal that the client no longer uses, which no statement names
     * @param generation the schema generation of its table: from generation 3 an aggregate with asynchronous writes and
     *                   a version is found only while it lives, and its delete leaves a tombstone
     * @return its statements
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public AggregateStatements translate(final SemanticModel model, final Concept concept, final Set<String> leftOut,
            final int generation) {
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
        final boolean guarded = concept.asynchronousWrites() && version.isPresent();
        final boolean tombstones = guarded && generation >= SqlDatabase.TOMBSTONES_GENERATION;
        final String alive = tombstones ? " AND " + q(Names.DELETED_AT_COLUMN) + " IS NULL" : "";
        // A tombstone keeps the identity, the version, and the values the model requires; it clears the others (D7).
        final String cleared = concept.attributes().stream().filter(attribute -> !attribute.required()
                && !attribute.name().equals(concept.version()) && !leftOut.contains(attribute.name()))
                .map(attribute -> ", " + q(Names.column(attribute)) + " = NULL").collect(Collectors.joining());
        final String names = columns.stream().map(column -> q(column.name())).collect(Collectors.joining(", "));
        return new AggregateStatements(concept.name(), columns, version,
                "SELECT " + names + " FROM " + table + " WHERE " + identity + " = ?" + alive,
                "INSERT INTO " + table + " (" + names + ") VALUES ("
                        + columns.stream().map(column -> "?").collect(Collectors.joining(", ")) + ")",
                "UPDATE " + table + " SET " + columns.stream().skip(1).map(column -> q(column.name()) + " = ?")
                        .collect(Collectors.joining(", ")) + " WHERE " + identity + " = ?" + (guarded ? "" : atVersion),
                "DELETE FROM " + table + " WHERE " + identity + " = ?" + atVersion,
                version.filter(column -> guarded).map(column -> "UPDATE " + table + " SET " + q(column) + " = ? WHERE "
                        + identity + " = ?"),
                version.filter(column -> guarded).map(column -> guard(concept, column, tombstones)), links, unmapped,
                version.filter(column -> tombstones).map(column -> "UPDATE " + table + " SET " + q(column) + " = ?, "
                        + q(Names.DELETED_AT_COLUMN) + " = ?" + cleared + " WHERE " + identity + " = ?"),
                model.eventsOf(concept.name()).isEmpty() ? Optional.empty() : Optional.of(recordEvent(concept)));
    }

    /** The insert of one event row, its payload cast from text, as every value is bound as text. */
    // [impl -> dsn~events-recorded-with-their-change~1]
    private String recordEvent(final Concept concept) {
        return "INSERT INTO " + qualified(Names.eventTable(concept)) + " (" + q(Names.column(concept.identity())) + ", "
                + q(Names.AGGREGATE_VERSION_COLUMN) + ", " + q(Names.SEQUENCE_COLUMN) + ", " + q(Names.EVENT_TYPE_COLUMN)
                + ", " + q(Names.EVENT_VERSION_COLUMN) + ", " + q(Names.RECORDED_AT_COLUMN) + ", "
                + q(Names.RECORDED_BY_COLUMN) + ", " + q(Names.PAYLOAD_COLUMN) + ") VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS "
                + this.dialect.columnType(net.skycomposer.semanticgraph.annotation.Datatype.JSON) + "))";
    }

    /**
     * @param concept    an aggregate
     * @param generation the schema generation of its table
     * @return its version guard as {@link #guard} writes it, when it has asynchronous writes and a version and is not
     *         append-only; the migration of the generation that has the guards creates it (ADR-36)
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    Optional<String> versionGuard(final Concept concept, final int generation) {
        return Names.keepsTombstones(concept) ? concept.versionAttribute().map(Names::column)
                .map(version -> guard(concept, version, generation >= SqlDatabase.TOMBSTONES_GENERATION))
                : Optional.empty();
    }

    /**
     * @param concept    an aggregate
     * @param generation the schema generation of its table
     * @return a query that answers whether its table has the guard this library writes: the function of this version,
     *         with its own SQLSTATEs, and the triggers that call it; empty when the aggregate has no guard
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    Optional<String> guardCheck(final Concept concept, final int generation) {
        if (!Names.keepsTombstones(concept)) {
            return Optional.empty();
        }
        final String table = Names.table(concept);
        final String function = this.schema.map(name -> q(name) + ".").orElse("") + GUARD_FUNCTION + "()";
        final String version = concept.versionAttribute().map(Names::column).orElseThrow();
        final String trigger = "EXISTS (SELECT 1 FROM pg_trigger WHERE tgrelid = to_regclass('" + qualified(table)
                + "') AND tgfoid = to_regprocedure('" + function + "') AND tgname = '";
        return Optional.of("SELECT COALESCE(position('" + DELETED_SQLSTATE + "' IN (SELECT prosrc FROM pg_proc WHERE oid "
                + "= to_regprocedure('" + function + "'))), 0) > 0 AND " + trigger + table + "_" + version + "_guard')"
                + (generation >= SqlDatabase.TOMBSTONES_GENERATION ? " AND " + trigger + table + "_insert_guard')" : ""));
    }

    /**
     * The version guard of an aggregate with asynchronous writes, one idempotent statement: a trigger on its table that
     * refuses an update that writes the version column with anything but the stored version plus one. An asynchronous
     * save has no row count, so without it a stale save would change nothing at apply and no one would know; with it
     * the gateway keeps the stale transaction as a dead letter, and none of its writes is applied. A migration's update
     * that does not write the version column passes. The trigger function is shared by the schema's tables and created
     * once, under a lock, so two clients that start together create it once.
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    private String guard(final Concept concept, final String version, final boolean tombstones) {
        final String table = Names.table(concept);
        final String function = this.schema.map(name -> q(name) + ".").orElse("") + GUARD_FUNCTION;
        final String trigger = table + "_" + version + "_guard";
        return "DO $guard$ BEGIN\n"
                + "PERFORM pg_advisory_xact_lock(hashtext('semantic_graph_version_guard'));\n"
                // A guard created before its own SQLSTATEs is replaced, so a dead letter tells a stale save, and a
                // write of a deleted aggregate, by them.
                + "IF to_regprocedure('" + function + "()') IS NULL OR position('" + DELETED_SQLSTATE + "' IN (SELECT "
                + "prosrc FROM pg_proc WHERE oid = to_regprocedure('" + function + "()'))) = 0 THEN\n"
                + "CREATE OR REPLACE FUNCTION " + function + "() RETURNS trigger LANGUAGE plpgsql AS $function$\n"
                + "DECLARE\n"
                + "    stored bigint := (to_jsonb(OLD) ->> TG_ARGV[0])::bigint;\n"
                + "    written bigint := (to_jsonb(NEW) ->> TG_ARGV[0])::bigint;\n"
                + "    deleted boolean;\n"
                + "BEGIN\n"
                + "    IF TG_OP = 'INSERT' THEN\n"
                + "        EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I.%I WHERE %I::text = $1 AND "
                + Names.DELETED_AT_COLUMN + " IS NOT NULL)', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_ARGV[1])\n"
                + "            INTO deleted USING to_jsonb(NEW) ->> TG_ARGV[1];\n"
                + "        IF deleted THEN\n"
                + "            RAISE EXCEPTION 'E-SGR-SQL-7: The % % was deleted, and its identity is not used again. "
                + "Give a new aggregate a new identity.', TG_TABLE_NAME, to_jsonb(NEW) ->> TG_ARGV[1] USING ERRCODE = '"
                + DELETED_SQLSTATE + "';\n"
                + "        END IF;\n"
                + "        RETURN NEW;\n"
                + "    END IF;\n"
                + "    IF (to_jsonb(OLD) ->> '" + Names.DELETED_AT_COLUMN + "') IS NOT NULL THEN\n"
                + "        RAISE EXCEPTION 'E-SGR-SQL-7: The % % was deleted at version %, and no save changes it again. "
                + "Find what is stored; give a new aggregate a new identity.', TG_TABLE_NAME, to_jsonb(OLD) ->> "
                + "TG_ARGV[1], stored USING ERRCODE = '" + DELETED_SQLSTATE + "';\n"
                + "    END IF;\n"
                + "    IF written IS DISTINCT FROM stored + 1 THEN\n"
                + "        RAISE EXCEPTION 'E-SGR-SQL-6: Another save changed the % % first: it is at version %, and this "
                + "save writes version %. Find it again, apply the change to what is stored, and save it again.',\n"
                + "            TG_TABLE_NAME, to_jsonb(OLD) ->> TG_ARGV[1], stored, written USING ERRCODE = '"
                + GUARD_SQLSTATE + "';\n"
                + "    END IF;\n"
                + "    RETURN NEW;\n"
                + "END $function$;\n"
                + "END IF;\n"
                + "IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgrelid = to_regclass('" + qualified(table)
                + "') AND tgname = '" + trigger + "') THEN\n"
                + "CREATE TRIGGER " + q(trigger) + " BEFORE UPDATE OF " + q(version) + " ON " + qualified(table)
                + " FOR EACH ROW EXECUTE FUNCTION " + function + "('" + version + "', '"
                + Names.column(concept.identity()) + "');\n"
                + "END IF;\n"
                + (tombstones ? "IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgrelid = to_regclass('" + qualified(table)
                        + "') AND tgname = '" + table + "_insert_guard') THEN\n"
                        + "CREATE TRIGGER " + q(table + "_insert_guard") + " BEFORE INSERT ON " + qualified(table)
                        + " FOR EACH ROW EXECUTE FUNCTION " + function + "('" + version + "', '"
                        + Names.column(concept.identity()) + "');\n"
                        + "END IF;\n" : "")
                + "END $guard$";
    }

    private String q(final String identifier) {
        return this.dialect.quote(identifier);
    }

    private String qualified(final String table) {
        return this.schema.map(name -> q(name) + "." + q(table)).orElse(q(table));
    }
}

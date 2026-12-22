package net.skycomposer.semanticgraph.sql.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Link;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;

class AggregateStatementTranslatorTest {
    private static final Concept ACCOUNT = new Concept("Account", "x.Account", ConceptKind.AGGREGATE, "", "",
            List.of(), new Attribute("accountNumber", Datatype.TEXT, true), List.of(new Attribute("balance",
                    Datatype.DECIMAL, false), new Attribute("version", Datatype.BIGINT, true)), List.of(
                            new Relationship("paidTo", "Account", Cardinality.MANY, "", false, false),
                            new Relationship("branch", "Branch", Cardinality.OPTIONAL, "", false, false),
                            new Relationship("address", "Address", Cardinality.OPTIONAL, "", false, false)),
            List.of(), true, "version");
    private static final Concept BRANCH = new Concept("Branch", "x.Branch", ConceptKind.AGGREGATE, "", "", List.of(),
            new Attribute("branchId", Datatype.UUID, true), List.of(new Attribute("city", Datatype.TEXT, false)),
            List.of(), List.of(), false);
    private static final Concept ADDRESS = new Concept("Address", "x.Address", ConceptKind.VALUE_OBJECT, "", "",
            List.of(), null, List.of(new Attribute("city", Datatype.TEXT, false)), List.of(), List.of(), false);
    private static final SemanticModel MODEL = new SemanticModel("urn:x#", "x", List.of(ACCOUNT, BRANCH, ADDRESS),
            List.of());

    // [utest -> dsn~sql-generated-by-a-module-per-database~1]
    @Test
    void generatesTheStatementsOfAVersionedAggregateWithItsReferencesAndLinkTables() {
        final AggregateStatements account = new PostgresqlDatabase().aggregateStatements(MODEL, "Account",
                Optional.of("bank"));

        assertThat(account.columns()).containsExactly(new Column("accountNumber", "account_number", false),
                new Column("balance", "balance", false), new Column("version", "version", false),
                new Column("branch", "branch_id", true));
        assertThat(account.version()).contains("version");
        assertThat(account.select()).isEqualTo("SELECT \"account_number\", \"balance\", \"version\", \"branch_id\" "
                + "FROM \"bank\".\"account\" WHERE \"account_number\" = ? AND \"deleted_at\" IS NULL");
        assertThat(account.insert()).isEqualTo("INSERT INTO \"bank\".\"account\" (\"account_number\", \"balance\", "
                + "\"version\", \"branch_id\") VALUES (?, ?, ?, ?)");
        // The account has asynchronous writes: its version guard checks the version at apply (ADR-36).
        assertThat(account.update()).isEqualTo("UPDATE \"bank\".\"account\" SET \"balance\" = ?, \"version\" = ?, "
                + "\"branch_id\" = ? WHERE \"account_number\" = ?");
        assertThat(account.delete()).isEqualTo("DELETE FROM \"bank\".\"account\" WHERE \"account_number\" = ? "
                + "AND \"version\" = ?");
        assertThat(account.links()).containsExactly(new Link("paidTo",
                "SELECT \"target_id\" FROM \"bank\".\"account_paid_to\" WHERE \"source_id\" = ? ORDER BY \"target_id\"",
                "INSERT INTO \"bank\".\"account_paid_to\" (\"source_id\", \"target_id\") VALUES (?, ?)",
                "DELETE FROM \"bank\".\"account_paid_to\" WHERE \"source_id\" = ?"));
        assertThat(account.unmapped()).containsExactly("address");
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void guardsTheVersionOfAnAggregateWithAsynchronousWritesAndChecksAVersionedSynchronousOneByItsStatements() {
        final AggregateStatements account = new PostgresqlDatabase().aggregateStatements(MODEL, "Account",
                Optional.of("bank"));
        final Concept synchronous = new Concept("Ledger", "x.Ledger", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("ledgerId", Datatype.TEXT, true), List.of(new Attribute("version", Datatype.BIGINT,
                        true)), List.of(), List.of(), false, "version");
        final AggregateStatements ledger = new PostgresqlDatabase().aggregateStatements(new SemanticModel("urn:x#",
                "x", List.of(synchronous), List.of()), "Ledger", Optional.empty());

        assertThat(account.advance()).contains("UPDATE \"bank\".\"account\" SET \"version\" = ? WHERE "
                + "\"account_number\" = ?");
        assertThat(account.guard().orElseThrow()).startsWith("DO $guard$").contains(
                "pg_advisory_xact_lock(hashtext('semantic_graph_version_guard'))",
                "CREATE OR REPLACE FUNCTION \"bank\".semantic_graph_version_guard_1() RETURNS trigger",
                // A guard created before its own SQLSTATEs is replaced (keep-a-deleted-aggregate-as-a-tombstone).
                "position('SGR07' IN (SELECT prosrc FROM pg_proc WHERE oid = "
                        + "to_regprocedure('\"bank\".semantic_graph_version_guard_1()'))) = 0",
                "IF written IS DISTINCT FROM stored + 1 THEN", "RAISE EXCEPTION 'E-SGR-SQL-6: ",
                "stored, written USING ERRCODE = 'SGR06';",
                "tgrelid = to_regclass('\"bank\".\"account\"') AND tgname = 'account_version_guard'",
                "CREATE TRIGGER \"account_version_guard\" BEFORE UPDATE OF \"version\" ON \"bank\".\"account\" "
                        + "FOR EACH ROW EXECUTE FUNCTION \"bank\".semantic_graph_version_guard_1('version', "
                        + "'account_number')").endsWith("END $guard$");
        assertThat(ledger.update()).endsWith("WHERE \"ledger_id\" = ? AND \"version\" = ?");
        assertThat(ledger.advance()).isEmpty();
        assertThat(ledger.guard()).isEmpty();
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void keepsADeletedAggregateAsATombstoneFromTheThirdSchemaGeneration() {
        final AggregateStatements account = new PostgresqlDatabase().aggregateStatements(MODEL, "Account",
                Optional.of("bank"), Set.of(), 3);
        final AggregateStatements earlier = new PostgresqlDatabase().aggregateStatements(MODEL, "Account",
                Optional.of("bank"), Set.of(), 2);

        // The delete marks the row at its next version and clears the optional balance; the identity stays.
        assertThat(account.tombstone()).contains("UPDATE \"bank\".\"account\" SET \"version\" = ?, \"deleted_at\" "
                + "= ?, \"balance\" = NULL WHERE \"account_number\" = ?");
        assertThat(account.guard().orElseThrow()).contains(
                "IF TG_OP = 'INSERT' THEN", "AND deleted_at IS NOT NULL)', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_ARGV[1])",
                "RAISE EXCEPTION 'E-SGR-SQL-7: The % % was deleted, and its identity is not used again.",
                "IF (to_jsonb(OLD) ->> 'deleted_at') IS NOT NULL THEN",
                "TG_ARGV[1], stored USING ERRCODE = 'SGR07';",
                "CREATE TRIGGER \"account_insert_guard\" BEFORE INSERT ON \"bank\".\"account\" FOR EACH ROW "
                        + "EXECUTE FUNCTION \"bank\".semantic_graph_version_guard_1('version', 'account_number')");
        assertThat(account.guard().orElseThrow().indexOf("'SGR07'")).as("the mark is checked before the version")
                .isLessThan(account.guard().orElseThrow().indexOf("IF written IS DISTINCT"));
        assertThat(earlier.tombstone()).isEmpty();
        assertThat(earlier.select()).doesNotContain("deleted_at");
        assertThat(earlier.guard().orElseThrow()).doesNotContain("account_insert_guard");
        assertThat(new PostgresqlDatabase().aggregateStatements(MODEL, "Branch", Optional.empty(), Set.of(), 3)
                .tombstone()).as("an aggregate with synchronous writes deletes its row").isEmpty();
    }

    @Test
    void changesAnAggregateWithoutAVersionByItsIdentityOnly() {
        final AggregateStatements branch = new PostgresqlDatabase().aggregateStatements(MODEL, "Branch",
                Optional.empty());

        assertThat(branch.version()).isEmpty();
        assertThat(branch.update()).isEqualTo("UPDATE \"branch\" SET \"city\" = ? WHERE \"branch_id\" = ?");
        assertThat(branch.delete()).isEqualTo("DELETE FROM \"branch\" WHERE \"branch_id\" = ?");
    }

    // [utest -> dsn~every-model-version-switches-without-a-pause~1]
    @Test
    void namesNoDeprecatedAttributeTheClientNoLongerUsesAndKeepsTheOthers() {
        final Concept customer = new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("customerId", Datatype.TEXT, true), List.of(new Attribute("fullName", Datatype.TEXT,
                        false), new Attribute("nickname", Datatype.TEXT, false, "2", "fullName"),
                        new Attribute("title", Datatype.TEXT, false, "2", "")), List.of(), List.of(), false);
        final SemanticModel model = new SemanticModel("urn:x#", "x", List.of(customer), List.of());

        final AggregateStatements statements = new PostgresqlDatabase().aggregateStatements(model, "Customer",
                Optional.empty(), Set.of("nickname", "fullName"));

        assertThat(statements.columns()).extracting(Column::member).containsExactly("customerId", "fullName",
                "title");
        assertThat(statements.insert()).isEqualTo("INSERT INTO \"customer\" (\"customer_id\", \"full_name\", "
                + "\"title\") VALUES (?, ?, ?)");
        assertThat(statements.select()).doesNotContain("nickname");
        assertThat(statements.update()).doesNotContain("nickname");
    }

    @Test
    void createsAndAddsTheVersionColumnWithTheDefaultZero() {
        assertThat(new PostgresqlDatabase().relationalSchema(MODEL, Optional.empty()).getFirst())
                .contains("\"version\" BIGINT NOT NULL DEFAULT 0");
    }

    // [utest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Test
    void keysAnAsynchronousWriteByTheAggregateItsEncodedIdentityAndTheVersionItWrites() {
        assertThat(WriteMarker.idempotencyKey("Payment", "p 1'x", 3)).isEqualTo("Payment:p+1%27x:3");
        assertThat(WriteMarker.asynchronous(Optional.of("Payment:p-1:1")))
                .isEqualTo("/* sgc: async key='Payment:p-1:1' */ ");
        assertThat(WriteMarker.asynchronous(Optional.empty())).isEqualTo("/* sgc: async */ ");
    }

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void createsTheEventTableOfAnAggregateWithEventsAndInsertsOneEventRow() {
        final SemanticModel model = new SemanticModel("urn:x#", "x", List.of(ACCOUNT, BRANCH, ADDRESS), List.of(
                new EventType("AccountClosed", "x.AccountClosed", "Account", 1, List.of(new Attribute("closedAt",
                        Datatype.TIMESTAMP, false)))));
        final PostgresqlDatabase database = new PostgresqlDatabase();

        assertThat(database.relationalSchema(model, Optional.of("bank"))).contains("""
                CREATE TABLE IF NOT EXISTS "bank"."account_event" (
                    "account_number" TEXT NOT NULL,
                    "aggregate_version" BIGINT NOT NULL,
                    "sequence" INTEGER NOT NULL,
                    "event_type" TEXT NOT NULL,
                    "event_version" INTEGER NOT NULL,
                    "recorded_at" TIMESTAMP WITH TIME ZONE NOT NULL,
                    "recorded_by" TEXT NOT NULL,
                    "payload" JSONB NOT NULL,
                    PRIMARY KEY ("account_number", "aggregate_version", "sequence")
                )""").noneMatch(statement -> statement.contains("branch_event"));
        assertThat(database.aggregateStatements(model, "Account", Optional.of("bank")).recordEvent()).contains(
                "INSERT INTO \"bank\".\"account_event\" (\"account_number\", \"aggregate_version\", \"sequence\", "
                        + "\"event_type\", \"event_version\", \"recorded_at\", \"recorded_by\", \"payload\") VALUES "
                        + "(?, ?, ?, ?, ?, ?, ?, CAST(? AS JSONB))");
        assertThat(database.aggregateStatements(model, "Branch", Optional.empty()).recordEvent()).isEmpty();
        assertThat(database.schemaChange(net.skycomposer.semanticgraph.model.change.ModelChange.between(MODEL, model),
                Optional.empty())).singleElement().asString().startsWith(
                        "CREATE TABLE IF NOT EXISTS \"account_event\"");
    }

    /**
     * The body of the guard function this library's migrations create. A change of it is a new behavior: a new function
     * version and a new schema generation, so the next migration replaces the guard on every table, also when the
     * semantic model did not change; a client of the earlier release keeps the function it created.
     */
    private static final String GUARD_1_BODY = "2d149ea6c4de7f6e7f89d7a8893f1461ce5cd374a2f326f0b1838457ee605696";

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void aChangedGuardBodyNeedsANewFunctionVersionAndSchemaGeneration() throws NoSuchAlgorithmException {
        final String guard = new AggregateStatementTranslator(new PostgresqlDialect(), Optional.empty())
                .versionGuard(ACCOUNT, SqlDatabase.SCHEMA_GENERATION).orElseThrow();
        final String body = guard.substring(guard.indexOf("$function$"), guard.lastIndexOf("$function$"));

        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(
                StandardCharsets.UTF_8)))).as("The body of the version guard changed: give it the function version after "
                        + "%s and the next schema generation (SqlDatabase.SCHEMA_GENERATION), then record its digest "
                        + "here", AggregateStatementTranslator.GUARD_FUNCTION).isEqualTo(GUARD_1_BODY);
        assertThat(AggregateStatementTranslator.GUARD_FUNCTION).isEqualTo("semantic_graph_version_guard_1");
        assertThat(SqlDatabase.SCHEMA_GENERATION).isEqualTo(SqlDatabase.GUARDS_GENERATION);
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void theMigrationOfTheGuardsGenerationCreatesTheGuardsAndTheStartOnlyChecksThem() {
        final RelationalSchemaTranslator schema = new RelationalSchemaTranslator(new PostgresqlDialect(),
                Optional.empty());

        assertThat(schema.translate(MODEL, SqlDatabase.GUARDS_GENERATION)).filteredOn(statement -> statement
                .contains(AggregateStatementTranslator.GUARD_FUNCTION)).singleElement().asString()
                .contains("CREATE TRIGGER \"account_version_guard\"", "CREATE TRIGGER \"account_insert_guard\"");
        assertThat(schema.translate(MODEL, SqlDatabase.GUARDS_GENERATION - 1)).noneMatch(statement -> statement
                .contains(AggregateStatementTranslator.GUARD_FUNCTION));
        final ModelChange unchanged = ModelChange.between(MODEL, MODEL);
        assertThat(schema.change(unchanged, SqlDatabase.GUARDS_GENERATION - 1, SqlDatabase.GUARDS_GENERATION))
                .filteredOn(statement -> statement.contains(AggregateStatementTranslator.GUARD_FUNCTION)).hasSize(1);
        assertThat(schema.change(unchanged, SqlDatabase.GUARDS_GENERATION, SqlDatabase.GUARDS_GENERATION)).isEmpty();
        assertThat(new PostgresqlDatabase().versionGuardCheck(MODEL, "Account", Optional.of("bank"),
                SqlDatabase.GUARDS_GENERATION)).hasValueSatisfying(check -> assertThat(check).startsWith("SELECT ")
                        .contains("'\"bank\".semantic_graph_version_guard_1()'", "account_version_guard",
                                "account_insert_guard", "SGR07"));
        assertThat(new PostgresqlDatabase().versionGuardCheck(MODEL, "Branch", Optional.empty(),
                SqlDatabase.GUARDS_GENERATION)).isEmpty();
    }
}

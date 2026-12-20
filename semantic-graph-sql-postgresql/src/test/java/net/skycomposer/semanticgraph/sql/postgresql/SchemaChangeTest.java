package net.skycomposer.semanticgraph.sql.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelVersion;

// [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
class SchemaChangeTest {
    private static final PostgresqlDatabase DATABASE = new PostgresqlDatabase();
    private static final Attribute ID = new Attribute("customerId", Datatype.TEXT, true);
    private static final Concept ACCOUNT = new Concept("Account", "x.Account", ConceptKind.AGGREGATE, "", "", List.of(),
            new Attribute("accountNumber", Datatype.BIGINT, true), List.of(), List.of(), List.of(), false);
    private static final Concept ADDRESS = new Concept("Address", "x.Address", ConceptKind.VALUE_OBJECT, "", "",
            List.of(), null, List.of(new Attribute("city", Datatype.TEXT, false)), List.of(), List.of(), false);

    @Test
    void addsTablesColumnsReferencesLinksAndValuesAndRelaxesARequiredColumn() {
        final Concept segment = new Concept("Segment", "x.Segment", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("segmentId", Datatype.UUID, true), List.of(), List.of(), List.of(), false);
        final Concept vip = new Concept("Vip", "x.Vip", ConceptKind.CONCEPT, "", "", List.of("Customer"), null,
                List.of(), List.of(), List.of(), false);
        final ModelChange change = ModelChange.between(
                model(customer(List.of(new Attribute("name", Datatype.TEXT, true)), List.of())),
                model(customer(List.of(new Attribute("name", Datatype.TEXT, false), new Attribute("age",
                        Datatype.INTEGER, false)), List.of(relation("home", "Account", Cardinality.OPTIONAL),
                                relation("owns", "Account", Cardinality.MANY), relation("livesAt", "Address",
                                        Cardinality.OPTIONAL))), segment, vip));

        assertThat(DATABASE.schemaChange(change, Optional.of("shop"))).containsExactly(
                "ALTER TABLE \"shop\".\"customer\" ADD COLUMN IF NOT EXISTS \"age\" INTEGER",
                "ALTER TABLE \"shop\".\"customer\" ADD COLUMN IF NOT EXISTS \"home_id\" BIGINT",
                "CREATE INDEX IF NOT EXISTS \"customer_home_id_idx\" ON \"shop\".\"customer\" (\"home_id\")",
                "CREATE TABLE IF NOT EXISTS \"shop\".\"customer_owns\" (\n    \"source_id\" TEXT NOT NULL,\n"
                        + "    \"target_id\" BIGINT NOT NULL,\n    PRIMARY KEY (\"source_id\", \"target_id\")\n)",
                "CREATE INDEX IF NOT EXISTS \"customer_owns_target_id_idx\" ON \"shop\".\"customer_owns\" (\"target_id\")",
                "ALTER TABLE \"shop\".\"customer\" ADD COLUMN IF NOT EXISTS \"lives_at\" JSONB",
                "CREATE TABLE IF NOT EXISTS \"shop\".\"segment\" (\n    \"segment_id\" UUID PRIMARY KEY\n)",
                "ALTER TABLE \"shop\".\"customer\" ALTER COLUMN \"name\" DROP NOT NULL");
    }

    // [utest -> dsn~released-models-keep-their-schema-generation~1]
    @Test
    void marksTheTableOfAnAggregateWithAsynchronousWritesForTombstonesFromTheThirdGeneration() {
        final Concept wallet = new Concept("Wallet", "x.Wallet", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("walletId", Datatype.TEXT, true), List.of(new Attribute("version", Datatype.BIGINT, true)),
                List.of(), List.of(), true, "version");
        final Concept purse = new Concept("Purse", "x.Purse", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("purseId", Datatype.TEXT, true), List.of(new Attribute("version", Datatype.BIGINT, true)),
                List.of(), List.of(), true, "version");
        final ModelChange unchanged = ModelChange.between(model(wallet), model(wallet));
        final ModelChange added = ModelChange.between(model(wallet), model(wallet, purse));

        assertThat(DATABASE.schemaChange(unchanged, Optional.empty(), 2, 3)).containsExactly(
                "ALTER TABLE \"wallet\" ADD COLUMN IF NOT EXISTS \"deleted_at\" TIMESTAMP WITH TIME ZONE");
        assertThat(DATABASE.schemaChange(unchanged, Optional.empty(), 3, 3)).isEmpty();
        assertThat(DATABASE.schemaChange(added, Optional.empty(), 3, 3)).singleElement().asString()
                .startsWith("CREATE TABLE IF NOT EXISTS \"purse\"").contains("\"deleted_at\" TIMESTAMP WITH TIME ZONE");
        assertThat(DATABASE.relationalSchema(model(wallet), Optional.empty(), 3)).filteredOn(statement -> statement
                .contains("deleted_at")).singleElement().asString().startsWith("CREATE TABLE IF NOT EXISTS \"wallet\"")
                .as("an aggregate with synchronous writes, the account, deletes its row");
        assertThat(DATABASE.relationalSchema(model(wallet), Optional.empty(), 2)).noneMatch(statement -> statement
                .contains("deleted_at"));
    }

    // [utest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    @Test
    void givesTheTablesOfAnAppendOnlyAggregateATriggerThatRefusesUpdatesAndDeletes() {
        final Concept receipt = new Concept("Receipt", "x.Receipt", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("receiptId", Datatype.TEXT, true), List.of(new Attribute("amount", Datatype.DECIMAL,
                        true)), List.of(relation("pays", "Account", Cardinality.MANY)), List.of(), true, "", true);

        final List<String> statements = DATABASE.relationalSchema(model(receipt, ACCOUNT), Optional.of("shop"), 3);

        assertThat(statements).filteredOn(statement -> statement.contains("semantic_graph_append_only"))
                .containsExactly("CREATE OR REPLACE FUNCTION \"shop\".semantic_graph_append_only() RETURNS trigger "
                        + "LANGUAGE plpgsql AS $function$\nBEGIN\n    RAISE EXCEPTION 'E-SGR-SQL-9: The rows of % are "
                        + "append-only, and % changes none of them. Record a new aggregate that names the one it "
                        + "corrects.', TG_TABLE_NAME, TG_OP USING ERRCODE = 'SGR08';\nEND\n$function$",
                        "CREATE OR REPLACE TRIGGER \"receipt_append_only\" BEFORE UPDATE OR DELETE ON \"shop\".\"receipt\" "
                                + "FOR EACH ROW EXECUTE FUNCTION \"shop\".semantic_graph_append_only()",
                        "CREATE OR REPLACE TRIGGER \"receipt_pays_append_only\" BEFORE UPDATE OR DELETE ON "
                                + "\"shop\".\"receipt_pays\" FOR EACH ROW EXECUTE FUNCTION "
                                + "\"shop\".semantic_graph_append_only()");
        assertThat(statements).filteredOn(statement -> statement.contains("deleted_at")).isEmpty();
        assertThat(DATABASE.appendOnlyGrants(model(receipt, ACCOUNT), Optional.of("shop"), "app")).containsExactly(
                "REVOKE UPDATE, DELETE, TRUNCATE ON \"shop\".\"receipt\" FROM \"app\"",
                "GRANT SELECT, INSERT ON \"shop\".\"receipt\" TO \"app\"",
                "REVOKE UPDATE, DELETE, TRUNCATE ON \"shop\".\"receipt_pays\" FROM \"app\"",
                "GRANT SELECT, INSERT ON \"shop\".\"receipt_pays\" TO \"app\"");
        assertThat(DATABASE.appendOnlyGrants(model(ACCOUNT), Optional.of("shop"), "app")).isEmpty();
    }

    @Test
    void keepsADeprecatedColumnAndCopiesItIntoItsSuccessorCastWhenTheDatatypeDiffers() {
        final ModelChange change = ModelChange.between(model(customer(List.of(new Attribute("age", Datatype.TEXT,
                false)), List.of())), model(customer(List.of(new Attribute("age", Datatype.TEXT, false, "2",
                        "years"), new Attribute("years", Datatype.INTEGER, false)), List.of())));

        assertThat(DATABASE.schemaChange(change, Optional.empty())).containsExactly(
                "ALTER TABLE \"customer\" ADD COLUMN IF NOT EXISTS \"years\" INTEGER",
                "UPDATE \"customer\" SET \"years\" = CAST(\"age\" AS INTEGER) WHERE \"years\" IS NULL");
    }

    @Test
    void dropsTheColumnsAndLinkTablesOfRemovedMembers() {
        final ModelChange change = ModelChange.between(model(customer(List.of(new Attribute("name", Datatype.TEXT,
                false, "2", "")), List.of(deprecated("home", "Account", Cardinality.OPTIONAL), deprecated("owns",
                        "Account", Cardinality.MANY), deprecated("livesAt", "Address", Cardinality.OPTIONAL)))),
                model(customer(List.of(), List.of())));

        assertThat(DATABASE.schemaChange(change, Optional.empty())).containsExactly(
                "ALTER TABLE \"customer\" DROP COLUMN IF EXISTS \"name\"",
                "ALTER TABLE \"customer\" DROP COLUMN IF EXISTS \"home_id\"",
                "DROP TABLE IF EXISTS \"customer_owns\"",
                "ALTER TABLE \"customer\" DROP COLUMN IF EXISTS \"lives_at\"");
    }

    @Test
    void changesNothingForAValueObjectOrATaxonomyConcept() {
        final Concept stricter = new Concept("Address", "x.Address", ConceptKind.VALUE_OBJECT, "", "", List.of(),
                null, List.of(new Attribute("city", Datatype.TEXT, false), new Attribute("zip", Datatype.TEXT, false)),
                List.of(), List.of(), false);
        final SemanticModel previous = model(customer(List.of(), List.of()));
        final SemanticModel next = new SemanticModel("urn:x#", "x", List.of(ACCOUNT, stricter, customer(List.of(),
                List.of())), List.of());

        assertThat(DATABASE.schemaChange(ModelChange.between(previous, next), Optional.empty())).isEmpty();
    }

    @Test
    void writesTheWholeSchemaFirstAndOnlyTheDifferenceAfterwards() {
        final SemanticModel first = model(customer(List.of(), List.of()));
        final SemanticModel second = model(customer(List.of(new Attribute("age", Datatype.INTEGER, false)),
                List.of()));

        assertThat(DATABASE.migration(ModelChange.between(SemanticModel.empty(), first), ModelVersion.FIRST))
                .isEqualTo(DATABASE.migration(first));
        assertThat(DATABASE.migration(ModelChange.between(first, second), ModelVersion.parse("1.1"))).isEqualTo(
                "-- Generated by the semantic graph composer from the change of the semantic model to version 1.1"
                        + " for PostgreSQL. Do not edit.\n\n"
                        + "ALTER TABLE \"customer\" ADD COLUMN IF NOT EXISTS \"age\" INTEGER;\n");
    }

    private static Relationship relation(final String name, final String target, final Cardinality cardinality) {
        return new Relationship(name, target, cardinality, "", false, false);
    }

    private static Relationship deprecated(final String name, final String target, final Cardinality cardinality) {
        return new Relationship(name, target, cardinality, "", false, false, "2", "");
    }

    private static Concept customer(final List<Attribute> attributes, final List<Relationship> relations) {
        return new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(), ID, attributes,
                relations, List.of(), false);
    }

    private static SemanticModel model(final Concept... concepts) {
        final List<Concept> all = new java.util.ArrayList<>(List.of(ACCOUNT, ADDRESS));
        all.addAll(List.of(concepts));
        return new SemanticModel("urn:x#", "x", all, List.of());
    }
}

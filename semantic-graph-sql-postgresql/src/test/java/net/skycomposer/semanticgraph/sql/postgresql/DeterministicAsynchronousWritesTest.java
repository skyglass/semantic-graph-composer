package net.skycomposer.semanticgraph.sql.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Link;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * Every write the PostgreSQL module generates for an aggregate with asynchronous writes is the same transaction when it
 * is resent or replayed: it calls no function whose value the database chooses when it applies it, names every column
 * it inserts, and relies on no default but a constant (keep-the-generated-asynchronous-writes-deterministic, D2).
 */
class DeterministicAsynchronousWritesTest {
    /** Functions and values the database chooses at apply time, so a replay would write another value. */
    private static final Pattern CHOSEN_AT_APPLY = Pattern.compile("(?i)\\b(now|clock_timestamp|statement_timestamp|"
            + "transaction_timestamp|timeofday|random|gen_random_uuid|uuid_generate_v[1-5]|nextval|txid_current)"
            + "\\s*\\(|\\b(current_timestamp|current_date|current_time|localtimestamp|localtime)\\b"
            + "|\\b(serial|bigserial|smallserial)\\b|generated\\s+(always|by\\s+default)\\s+as\\s+identity");
    private static final Pattern DEFAULT = Pattern.compile("(?i)\\bDEFAULT\\s+(\\S+)");
    private static final Pattern CONSTANT = Pattern.compile("(?i)-?\\d+(\\.\\d+)?|'[^']*'|TRUE|FALSE|NULL");

    private static final Concept ACCOUNT = new Concept("Account", "x.Account", ConceptKind.AGGREGATE, "", "",
            List.of(), new Attribute("accountNumber", Datatype.TEXT, true), List.of(new Attribute("kind",
                    Datatype.TEXT, true), new Attribute("balance", Datatype.DECIMAL, false), new Attribute("openedAt",
                            Datatype.TIMESTAMP, false), new Attribute("version", Datatype.BIGINT, true)), List.of(
                                    new Relationship("paidTo", "Account", Cardinality.MANY, "", false, false),
                                    new Relationship("branch", "Branch", Cardinality.OPTIONAL, "", false, false)),
            List.of(), true, "version");
    private static final Concept BRANCH = new Concept("Branch", "x.Branch", ConceptKind.AGGREGATE, "", "", List.of(),
            new Attribute("branchId", Datatype.UUID, true), List.of(new Attribute("city", Datatype.TEXT, false)),
            List.of(), List.of(), false);
    private static final SemanticModel BEFORE = new SemanticModel("urn:x#", "x", List.of(BRANCH), List.of());
    private static final SemanticModel MODEL = new SemanticModel("urn:x#", "x", List.of(ACCOUNT, BRANCH), List.of(
            new EventType("AccountClosed", "x.AccountClosed", "Account", 1, List.of(new Attribute("closedAt",
                    Datatype.TIMESTAMP, false)))));

    // [utest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Test
    void callsNoFunctionTheDatabaseChoosesAtApplyTime() {
        final List<String> writes = writes(statements());
        writes.addAll(schema());

        assertThat(writes).hasSizeGreaterThan(10).allSatisfy(statement -> assertThat(CHOSEN_AT_APPLY.matcher(statement)
                .find()).as("a value chosen at apply time in: " + statement).isFalse());
        assertThat(statements().tombstone().orElseThrow()).contains("\"deleted_at\" = ?");
    }

    @Test
    void namesEveryColumnItInserts() {
        final AggregateStatements account = statements();

        assertThat(account.insert()).contains(account.columns().stream().map(column -> "\"" + column.name() + "\"")
                .toArray(String[]::new));
        assertThat(placeholders(account.insert())).isEqualTo(account.columns().size());
        assertThat(account.links()).allSatisfy(link -> assertThat(placeholders(link.insert())).isEqualTo(2));
        assertThat(account.recordEvent().orElseThrow()).contains("\"recorded_at\"");
        assertThat(placeholders(account.recordEvent().orElseThrow())).isEqualTo(8);
    }

    @Test
    void reliesOnConstantDefaultsOnly() {
        final List<String> defaults = new ArrayList<>();
        for (final String statement : schema()) {
            final Matcher found = DEFAULT.matcher(statement);
            while (found.find()) {
                defaults.add(found.group(1).replaceAll("[,;)]+$", ""));
            }
        }

        assertThat(defaults).isNotEmpty().allSatisfy(value -> assertThat(CONSTANT.matcher(value).matches())
                .as("the default " + value).isTrue());
    }

    private static AggregateStatements statements() {
        return new PostgresqlDatabase().aggregateStatements(MODEL, "Account", Optional.of("bank"), Set.of(),
                SqlDatabase.TOMBSTONES_GENERATION);
    }

    /** The relational schema of the model and its change from a model without the account, both migrations' SQL. */
    private static List<String> schema() {
        final PostgresqlDatabase database = new PostgresqlDatabase();
        final List<String> schema = new ArrayList<>(database.relationalSchema(MODEL, Optional.of("bank")));
        schema.addAll(database.schemaChange(ModelChange.between(BEFORE, MODEL), Optional.of("bank")));
        return schema;
    }

    private static List<String> writes(final AggregateStatements account) {
        final List<String> writes = new ArrayList<>(List.of(account.insert(), account.update(), account.delete()));
        account.advance().ifPresent(writes::add);
        account.guard().ifPresent(writes::add);
        account.tombstone().ifPresent(writes::add);
        account.recordEvent().ifPresent(writes::add);
        for (final Link link : account.links()) {
            writes.add(link.insert());
            writes.add(link.deleteAll());
        }
        return writes;
    }

    private static int placeholders(final String statement) {
        return (int) statement.chars().filter(character -> character == '?').count();
    }
}

package net.skycomposer.semanticgraph.sql.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/**
 * A semantic query leaves a deleted aggregate out as what it asks for, but follows a reference into one, so a history
 * through a deleted aggregate stays whole (keep-a-deleted-aggregate-as-a-tombstone, D6).
 */
class TombstonesInQueriesTest {
    private static final SemanticModel BANK = new SemanticModel("urn:bank#", "bank", List.of(
            asynchronous("Transfer", "transferId", List.of(new Relationship("source", "Account", Cardinality.ONE, "",
                    false, false))),
            asynchronous("Account", "accountNumber", List.of())), List.of());

    private static Concept asynchronous(final String name, final String identity, final List<Relationship> relations) {
        return new Concept(name, "x." + name, ConceptKind.AGGREGATE, "", "", List.of(), new Attribute(identity,
                Datatype.TEXT, true), List.of(new Attribute("version", Datatype.BIGINT, true)), relations, List.of(), true,
                "version");
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void leavesADeletedAggregateOutOfWhatAQueryAsksForAndFollowsReferencesIntoIt() {
        final PostgresqlDatabase database = new PostgresqlDatabase();

        assertThat(database.query(BANK, SemanticQuery.from("Account").select("accountNumber")).statement())
                .endsWith("WHERE t0.\"deleted_at\" IS NULL");
        assertThat(database.query(BANK, SemanticQuery.from("Transfer").follow("source").select("accountNumber"))
                .statement()).as("the accounts the transfers asked for are live ones").endsWith("WHERE t1.\"deleted_at\" IS NULL")
                .doesNotContain("t0.\"deleted_at\"");
        assertThat(database.query(BANK, SemanticQuery.from("Account").select("accountNumber"), 2).statement())
                .as("a client whose tables have no mark yet").doesNotContain("deleted_at");
    }
}

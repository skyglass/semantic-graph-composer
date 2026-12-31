package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.spring.QueryLimits;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * Relationships followed any number of steps through a real gateway ({@code follow-transitive-relationships-with-recursive-sql}):
 * the reached set answers the money trail worked out by hand, a cycle included, a bounded step, a symmetric
 * relationship both ways, a path through a deleted account, and the same rows as a breadth-first search on a generated
 * graph. The fixture is written to the database directly; every query goes through {@code sgc-jdbc} and the gateway.
 */
@SemanticGraphTest(schema = "trail")
class RecursiveQueriesThroughTheGatewayIT {
    private static final SemanticModel MODEL = new SemanticModel("urn:semantic-graph:com.example.trail#", "trail",
            List.of(new Concept("Customer", "com.example.trail.Customer", ConceptKind.AGGREGATE, "", "", List.of(),
                    text("customerId", true), List.of(text("fullName", false)),
                    List.of(new Relationship("owns", "Account", Cardinality.MANY, "", false, false),
                            new Relationship("coOwnerOf", "Customer", Cardinality.MANY, "", false, true)),
                    List.of(), false),
                    new Concept("Account", "com.example.trail.Account", ConceptKind.AGGREGATE, "", "", List.of(),
                            text("accountNumber", true),
                            List.of(text("holder", false), new Attribute("version", Datatype.BIGINT, false)),
                            List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", true, false)),
                            List.of(), true, "version")),
            List.of());

    private static TestSchema trail;
    private static SemanticGraphTemplate template;
    private static JdbcTemplate database;
    private static String run;

    @BeforeAll
    static void createTheSchema(final TestSchema schema) {
        trail = schema;
        template = new SemanticGraphTemplate(new JdbcTemplate(trail.dataSource()), new SemanticGraphTranslator(MODEL,
                new PostgresqlDatabase(), Optional.of(trail.schema())));
        template.createRelationalSchema();
        database = new JdbcTemplate(trail.databaseDataSource());
        run = UUID.randomUUID().toString().substring(0, 8);
        // Ada owns a1 and a2; a1 -> a3 -> a4 -> a1 is a cycle, a4 -> a5 leaves it, a2 -> a6.
        customer("ada", "Ada " + run);
        customer("bob", "Bob " + run);
        customer("carol", "Carol " + run);
        for (final String account : List.of("a1", "a2", "a3", "a4", "a5", "a6")) {
            account(id(account));
        }
        link("customer_owns", id("ada"), id("a1"));
        link("customer_owns", id("ada"), id("a2"));
        for (final String[] paid : new String[][] {{"a1", "a3"}, {"a3", "a4"}, {"a4", "a1"}, {"a4", "a5"},
                {"a2", "a6"}}) {
            link("account_paid_to", id(paid[0]), id(paid[1]));
        }
        // Stored one way only: Bob co-owns with Ada, Bob with Carol.
        link("customer_co_owner_of", id("bob"), id("ada"));
        link("customer_co_owner_of", id("bob"), id("carol"));
    }

    @Test
    void followsATransitiveRelationshipAnyNumberOfStepsThroughACycle() {
        assertThat(accounts(trailOf("Ada").follow("paidTo"))).isEqualTo(ids("a1", "a3", "a4", "a5", "a6"));
    }

    @Test
    void boundsAPathByItsMaximum() {
        assertThat(accounts(trailOf("Ada").follow("paidTo", PathLength.between(1, 2))))
                .isEqualTo(ids("a3", "a4", "a6"));
    }

    @Test
    void followsASymmetricRelationshipBothWays() {
        final List<String> names = template.query(SemanticQuery.from("Customer").where("fullName", "Ada " + run)
                .follow("coOwnerOf", PathLength.anyNumber()).select("fullName")).stream()
                .map(row -> String.valueOf(row.get("fullName"))).sorted().toList();
        assertThat(names).containsExactly("Ada " + run, "Bob " + run, "Carol " + run);
    }

    @Test
    void continuesThroughADeletedAccountAndLeavesItOut() {
        final String other = "Other " + run;
        customer("other", other);
        for (final String account : List.of("b1", "b2", "b3")) {
            account(id(account));
        }
        link("customer_owns", id("other"), id("b1"));
        link("account_paid_to", id("b1"), id("b2"));
        link("account_paid_to", id("b2"), id("b3"));
        database.update("UPDATE " + trail.schema() + ".account SET deleted_at = now() WHERE account_number = ?",
                id("b2"));
        assertThat(accounts(trailOf("Other").follow("paidTo"))).isEqualTo(ids("b3"));
    }

    @Test
    void refusesAnAnswerOverTheRowLimitAndAPathOverItsLengthLimit() {
        final SemanticGraphTemplate limited = new SemanticGraphTemplate(new JdbcTemplate(trail.dataSource()),
                new SemanticGraphTranslator(MODEL, new PostgresqlDatabase(), Optional.of(trail.schema())),
                new QueryLimits(2, 3, Duration.ofSeconds(30)));
        assertThatThrownBy(() -> limited.query(trailOf("Ada").follow("paidTo").select("accountNumber")))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-SPR-34: ");
        assertThatThrownBy(() -> limited.query(trailOf("Ada").follow("paidTo", PathLength.between(1, 5))
                .select("accountNumber"))).isInstanceOf(SemanticGraphException.class)
                .hasMessageStartingWith("E-SGR-SPR-33: ");
        assertThat(limited.query(trailOf("Ada").follow("paidTo", PathLength.between(1, 1)).select("accountNumber")))
                .hasSize(2);
        // The same limits for a question in openCypher (R5).
        final Map<String, Object> ada = Map.of("name", "Ada " + run);
        assertThatThrownBy(() -> limited.query("openCypher", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)"
                + "-[:paidTo*]->(b:Account) RETURN DISTINCT b.accountNumber", ada))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-SPR-34: ");
        assertThatThrownBy(() -> limited.query("openCypher", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)"
                + "-[:paidTo*1..5]->(b:Account) RETURN DISTINCT b.accountNumber", ada))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-SPR-33: ");
    }

    @Test
    void answersAGeneratedGraphAsABreadthFirstSearchDoes() {
        final int accounts = 2_000;
        final String prefix = "g-" + run + "-";
        final Random random = new Random(7);
        final List<Object[]> rows = new ArrayList<>();
        final List<Object[]> payments = new ArrayList<>();
        final Map<Integer, Set<Integer>> paidTo = new LinkedHashMap<>();
        for (int i = 0; i < accounts; i++) {
            rows.add(new Object[] {prefix + i, "h", 1L});
            final Set<Integer> targets = new TreeSet<>();
            while (targets.size() < 2) {
                targets.add(random.nextInt(accounts));
            }
            paidTo.put(i, targets);
            final String source = prefix + i;
            targets.forEach(target -> payments.add(new Object[] {source, prefix + target}));
        }
        database.batchUpdate("INSERT INTO " + trail.schema()
                + ".account (account_number, holder, version) VALUES (?, ?, ?)", rows);
        database.batchUpdate("INSERT INTO " + trail.schema() + ".account_paid_to (source_id, target_id) VALUES (?, ?)",
                payments);
        customer("generated", "Generated " + run);
        link("customer_owns", id("generated"), prefix + 0);
        final List<String> expected = breadthFirst(paidTo, 0).stream().map(i -> prefix + i).sorted().toList();
        assertThat(accounts(trailOf("Generated").follow("paidTo"))).isEqualTo(expected);
        assertThat(openCypher("MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)-[:paidTo*]->(b:Account)"
                + " RETURN DISTINCT b.accountNumber", "Generated")).isEqualTo(expected);
    }

    // [itest -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    @Test
    void answersOpenCypherAsTheSameSemanticQueryThroughTheGateway() {
        final String cycle = "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)-[:paidTo*]->(b:Account)"
                + " RETURN DISTINCT b.accountNumber";
        assertThat(openCypher(cycle, "Ada")).isEqualTo(accounts(trailOf("Ada").follow("paidTo")))
                .isEqualTo(ids("a1", "a3", "a4", "a5", "a6"));
        assertThat(openCypher("MATCH (c:Customer)-[:owns]->(a:Account)-[:paidTo*1..2]->(b:Account) WHERE c.fullName ="
                + " 'Ada " + run + "' RETURN DISTINCT b.accountNumber", null))
                .isEqualTo(accounts(trailOf("Ada").follow("paidTo", PathLength.between(1, 2))));
        assertThat(openCypher("MATCH (c:Customer {fullName: $name})-[:coOwnerOf*]-(o:Customer) RETURN DISTINCT"
                + " o.fullName", "Ada")).hasSize(3);
        assertThat(openCypher("MATCH (c:Customer) WHERE c.fullName = 'x\\' OR \\'1\\'=\\'1' RETURN DISTINCT c.fullName",
                null)).isEmpty();
    }

    private static List<String> openCypher(final String text, final String name) {
        return template.query("openCypher", text, name == null ? Map.of() : Map.of("name", name + " " + run)).stream()
                .map(row -> String.valueOf(row.values().iterator().next())).sorted().toList();
    }

    private static SemanticQuery trailOf(final String name) {
        return SemanticQuery.from("Customer").where("fullName", name + " " + run).follow("owns");
    }

    private static List<String> accounts(final SemanticQuery query) {
        return template.query(query.select("accountNumber")).stream()
                .map(row -> String.valueOf(row.get("accountNumber"))).sorted().toList();
    }

    private static Set<Integer> breadthFirst(final Map<Integer, Set<Integer>> paidTo, final int start) {
        final Set<Integer> reached = new HashSet<>();
        Set<Integer> frontier = Set.of(start);
        while (!frontier.isEmpty()) {
            final Set<Integer> next = new HashSet<>();
            frontier.forEach(account -> next.addAll(paidTo.get(account)));
            next.removeAll(reached);
            reached.addAll(next);
            frontier = next;
        }
        return reached;
    }

    private static String id(final String name) {
        return name + "-" + run;
    }

    private static List<String> ids(final String... names) {
        return Arrays.stream(names).map(RecursiveQueriesThroughTheGatewayIT::id).sorted().toList();
    }

    private static void customer(final String name, final String fullName) {
        database.update("INSERT INTO " + trail.schema() + ".customer (customer_id, full_name) VALUES (?, ?)", id(name),
                fullName);
    }

    private static void account(final String accountNumber) {
        database.update("INSERT INTO " + trail.schema() + ".account (account_number, holder, version) VALUES (?, ?, 1)",
                accountNumber, "h");
    }

    private static void link(final String table, final String source, final String target) {
        database.update("INSERT INTO " + trail.schema() + "." + table + " (source_id, target_id) VALUES (?, ?)", source,
                target);
    }

    private static Attribute text(final String name, final boolean identity) {
        return new Attribute(name, Datatype.TEXT, identity);
    }
}

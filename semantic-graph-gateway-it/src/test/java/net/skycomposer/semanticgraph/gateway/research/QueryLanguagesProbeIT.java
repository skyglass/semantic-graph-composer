package net.skycomposer.semanticgraph.gateway.research;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * The probe of {@code research-sparql-and-cypher-as-query-languages-of-the-semantic-graph}: the same three questions
 * of a money trail in openCypher and in SPARQL, parsed into one graph pattern, answered by recursive SQL through the
 * gateway, checked against the rows worked out by hand (a cycle included) and against a breadth-first search on a
 * generated graph, and timed. Research only: it runs on demand, {@code -Dsemantic-graph.probe=true}, never in CI, and
 * writes its measurements to {@code target/probe/query-languages-probe.md}.
 */
@SemanticGraphTest(schema = "probe")
@EnabledIfSystemProperty(named = "semantic-graph.probe", matches = "true")
@EnabledIfSystemProperty(named = "semantic-graph.probe.execution", matches = "default")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class QueryLanguagesProbeIT {
    private static final String NS = "urn:semantic-graph:com.example.probe#";
    static final SemanticModel MODEL = new SemanticModel(NS, "probe", List.of(
            aggregate("Customer", "customerId", List.of(text("fullName")),
                    List.of(new Relationship("owns", "Account", Cardinality.MANY, "", false, false))),
            aggregate("Account", "accountNumber", List.of(text("holder")),
                    List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", true, false)))),
            List.of());
    private static final int ACCOUNTS = Integer.getInteger("semantic-graph.probe.accounts", 20_000);
    private static final int PAYMENTS_PER_ACCOUNT = Integer.getInteger("semantic-graph.probe.degree", 3);
    private static final int RUNS = 5;

    private static TestSchema probe;
    private static JdbcTemplate gateway;
    private static RecursiveSql sql;
    private static CypherSubset cypher;
    private static SparqlSubset sparql;
    private static String run;
    private static final StringBuilder REPORT = new StringBuilder();

    @BeforeAll
    static void createTheSchema(final TestSchema schema) {
        probe = schema;
        gateway = new JdbcTemplate(probe.dataSource());
        new SemanticGraphTemplate(gateway, new SemanticGraphTranslator(MODEL, new PostgresqlDatabase(),
                Optional.of(probe.schema()), probe.graph())).createRelationalSchema();
        final PatternResolver resolver = new PatternResolver(MODEL);
        sql = new RecursiveSql(probe.schema());
        cypher = new CypherSubset(resolver);
        sparql = new SparqlSubset(resolver, MODEL);
        run = UUID.randomUUID().toString().substring(0, 8);
        REPORT.append("# Query languages probe\n\nPostgreSQL behind the gateway, run ").append(run).append(".\n");
    }

    @AfterAll
    static void writeTheReport() throws Exception {
        final Path file = Path.of("target", "probe", "query-languages-probe.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, REPORT);
    }

    // ---- the money trail worked out by hand ----

    private static String id(final String name) {
        return name + "-" + run;
    }

    private static List<String> ids(final String... names) {
        return Arrays.stream(names).map(QueryLanguagesProbeIT::id).sorted().toList();
    }

    @Test
    @Order(1)
    void answersTheMoneyTrailWorkedOutByHand() {
        final String ada = "Ada " + run;
        insertCustomer(gateway, id("c-ada"), ada);
        insertCustomer(gateway, id("c-bob"), "Bob " + run);
        for (final String account : List.of("a1", "a2", "a3", "a4", "a5", "a6", "a7")) {
            gateway.update("INSERT INTO " + probe.schema() + ".account (account_number, holder) VALUES (?, ?)",
                    id(account), account);
        }
        for (final String[] owns : new String[][] {{"c-ada", "a1"}, {"c-ada", "a2"}, {"c-bob", "a7"}}) {
            link("customer_owns", owns[0], owns[1]);
        }
        // a1 -> a3 -> a4 -> a1 is a cycle; a4 -> a5 leaves it; a2 -> a6; Bob's a7 pays into the cycle.
        for (final String[] paid : new String[][] {{"a1", "a3"}, {"a3", "a4"}, {"a4", "a1"}, {"a4", "a5"},
                {"a2", "a6"}, {"a7", "a1"}}) {
            link("account_paid_to", paid[0], paid[1]);
        }
        final Map<String, Object> parameters = Map.of("name", ada);
        REPORT.append("\n## Worked out by hand\n\n| Question | openCypher | SPARQL | Rows | Expected |\n|---|---|---|---|---|\n");
        question("lookup", "MATCH (c:Customer {fullName: $name}) RETURN DISTINCT c.customerId",
                "PREFIX : <" + NS + "> SELECT DISTINCT ?id WHERE { ?c a :Customer ; :fullName \"" + ada
                        + "\" ; :customerId ?id }",
                parameters, List.of(id("c-ada")));
        question("two hops", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)-[:paidTo]->(b:Account)"
                        + " RETURN DISTINCT b.accountNumber",
                "PREFIX : <" + NS + "> SELECT DISTINCT ?n WHERE { ?c a :Customer ; :fullName \"" + ada
                        + "\" ; :owns ?a . ?a :paidTo ?b . ?b :accountNumber ?n }",
                parameters, ids("a3", "a6"));
        question("any number of hops", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)-[:paidTo*]->"
                        + "(b:Account) RETURN DISTINCT b.accountNumber",
                "PREFIX : <" + NS + "> SELECT DISTINCT ?n WHERE { ?c a :Customer ; :fullName \"" + ada
                        + "\" ; :owns ?a . ?a :paidTo+ ?b . ?b :accountNumber ?n }",
                parameters, ids("a1", "a3", "a4", "a5", "a6"));
        final GraphPattern bounded = cypher.parse("MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)"
                + "-[:paidTo*1..2]->(b:Account) RETURN DISTINCT b.accountNumber", parameters);
        for (final RecursiveSql.Form form : RecursiveSql.Form.values()) {
            assertThat(answer(bounded, form)).as("one or two hops, %s", form).isEqualTo(ids("a3", "a4", "a6"));
        }
        REPORT.append("| one or two hops (openCypher only) | `-[:paidTo*1..2]->` | none in SPARQL 1.1 | ")
                .append(ids("a3", "a4", "a6").size()).append(" | 3 |\n");
    }

    private static void question(final String name, final String cypherText, final String sparqlText,
            final Map<String, Object> parameters, final List<String> expected) {
        final GraphPattern fromCypher = cypher.parse(cypherText, parameters);
        final GraphPattern fromSparql = sparql.parse(sparqlText);
        assertThat(fromSparql).as("%s: the same pattern from both languages", name).isEqualTo(fromCypher);
        for (final RecursiveSql.Form form : RecursiveSql.Form.values()) {
            assertThat(answer(fromCypher, form)).as("%s, %s", name, form).isEqualTo(expected);
        }
        REPORT.append("| ").append(name).append(" | `").append(cypherText).append("` | `")
                .append(sparqlText.substring(sparqlText.indexOf("SELECT"))).append("` | ").append(expected.size())
                .append(" | ").append(expected.size()).append(" |\n");
    }

    private static List<String> answer(final GraphPattern pattern, final RecursiveSql.Form form) {
        final RecursiveSql.Statement statement = sql.translate(pattern, form);
        return gateway.queryForList(statement.sql(), String.class, statement.parameters().toArray()).stream()
                .sorted().toList();
    }

    // ---- the refusals ----

    @Test
    @Order(2)
    void refusesWhatTheSubsetDoesNotAnswer() {
        final Map<String, Object> name = Map.of("name", "x");
        final Map<String, String> refusedCypher = new LinkedHashMap<>();
        refusedCypher.put("OPTIONAL MATCH", "MATCH (c:Customer {fullName: $name}) OPTIONAL MATCH (c)-[:owns]->(a:Account) RETURN DISTINCT a.accountNumber");
        refusedCypher.put("WHERE", "MATCH (c:Customer) WHERE c.fullName = $name RETURN DISTINCT c.customerId");
        refusedCypher.put("RETURN without DISTINCT", "MATCH (c:Customer {fullName: $name}) RETURN c.customerId");
        refusedCypher.put("a literal in a filter", "MATCH (c:Customer {fullName: 'Ada'}) RETURN DISTINCT c.customerId");
        refusedCypher.put("a relationship to the left", "MATCH (a:Account)<-[:owns]-(c:Customer {fullName: $name}) RETURN DISTINCT a.accountNumber");
        refusedCypher.put("a path from two hops on", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)-[:paidTo*2..]->(b:Account) RETURN DISTINCT b.accountNumber");
        refusedCypher.put("a whole node returned", "MATCH (c:Customer {fullName: $name}) RETURN DISTINCT c");
        refusedCypher.put("an aggregate", "MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account) RETURN DISTINCT count(a)");
        refusedCypher.put("ORDER BY", "MATCH (c:Customer {fullName: $name}) RETURN DISTINCT c.customerId ORDER BY c.customerId");
        refusedCypher.put("a write", "CREATE (c:Customer {fullName: $name})");
        refusedCypher.put("an unknown label", "MATCH (c:Client {fullName: $name}) RETURN DISTINCT c.customerId");
        refusedCypher.put("an unknown relationship", "MATCH (c:Customer {fullName: $name})-[:sent]->(a:Account) RETURN DISTINCT a.accountNumber");
        REPORT.append("\n## Refused\n\n| Language | Construct | Message |\n|---|---|---|\n");
        refusedCypher.forEach((construct, text) -> {
            final Throwable refusal = catchRefusal(() -> sql.translate(cypher.parse(text, name),
                    RecursiveSql.Form.REACHED_SET));
            REPORT.append("| openCypher | ").append(construct).append(" | ").append(message(refusal)).append(" |\n");
        });
        final String p = "PREFIX : <" + NS + "> ";
        final Map<String, String> refusedSparql = new LinkedHashMap<>();
        refusedSparql.put("OPTIONAL", p + "SELECT DISTINCT ?n WHERE { ?c a :Customer ; :fullName \"x\" . OPTIONAL { ?c :owns ?a . ?a :accountNumber ?n } }");
        refusedSparql.put("FILTER", p + "SELECT DISTINCT ?id WHERE { ?c a :Customer ; :fullName ?f ; :customerId ?id FILTER (?f = \"x\") }");
        refusedSparql.put("SELECT without DISTINCT", p + "SELECT ?id WHERE { ?c a :Customer ; :customerId ?id }");
        refusedSparql.put("a zero-or-more path", p + "SELECT DISTINCT ?n WHERE { ?c a :Customer ; :owns ?a . ?a :paidTo* ?b . ?b :accountNumber ?n }");
        refusedSparql.put("an inverse path", p + "SELECT DISTINCT ?n WHERE { ?c a :Customer ; :owns ?a . ?a ^:paidTo ?b . ?b :accountNumber ?n }");
        refusedSparql.put("an alternative path", p + "SELECT DISTINCT ?n WHERE { ?c a :Customer ; :owns ?a . ?a (:paidTo|:owns) ?b . ?b :accountNumber ?n }");
        refusedSparql.put("UNION", p + "SELECT DISTINCT ?id WHERE { { ?c a :Customer ; :customerId ?id } UNION { ?c a :Customer ; :fullName ?id } }");
        refusedSparql.put("an IRI outside the ontology", "SELECT DISTINCT ?n WHERE { ?c a <http://schema.org/Person> ; <http://schema.org/name> ?n }");
        refusedSparql.put("a branch", p + "SELECT DISTINCT ?n WHERE { ?c a :Customer ; :owns ?a ; :owns ?b . ?b :accountNumber ?n }");
        refusedSparql.put("ORDER BY", p + "SELECT DISTINCT ?id WHERE { ?c a :Customer ; :customerId ?id } ORDER BY ?id");
        refusedSparql.forEach((construct, text) -> {
            final Throwable refusal = catchRefusal(() -> sparql.parse(text));
            REPORT.append("| SPARQL | ").append(construct).append(" | ").append(message(refusal)).append(" |\n");
        });
    }

    private static Throwable catchRefusal(final Runnable parse) {
        try {
            parse.run();
        } catch (final RuntimeException refusal) {
            return refusal;
        }
        return null;
    }

    private static String message(final Throwable refusal) {
        if (refusal == null) {
            return "**not refused**: answered by the subset";
        }
        final String text = refusal instanceof SubsetRefusal ? refusal.getMessage()
                : refusal.getClass().getSimpleName() + ": " + refusal.getMessage();
        return text.replace("|", "\\|").replace("\n", " ").lines().findFirst().orElse("");
    }

    // ---- the generated graph ----

    @Test
    @Order(3)
    void answersAGeneratedGraphAsABreadthFirstSearchDoesAndTimesIt() {
        final JdbcTemplate database = new JdbcTemplate(probe.databaseDataSource());
        final Random random = new Random(42);
        final String prefix = "g-" + run + "-";
        final List<Object[]> accounts = new ArrayList<>();
        for (int i = 0; i < ACCOUNTS; i++) {
            accounts.add(new Object[] {prefix + i, "holder " + i});
        }
        database.batchUpdate("INSERT INTO " + probe.schema() + ".account (account_number, holder) VALUES (?, ?)",
                accounts);
        final Map<Integer, Set<Integer>> paidTo = new LinkedHashMap<>();
        final List<Object[]> payments = new ArrayList<>();
        for (int i = 0; i < ACCOUNTS; i++) {
            final Set<Integer> targets = new TreeSet<>();
            while (targets.size() < PAYMENTS_PER_ACCOUNT) {
                final int target = random.nextInt(ACCOUNTS);
                if (target != i) {
                    targets.add(target);
                }
            }
            paidTo.put(i, targets);
            for (final int target : targets) {
                payments.add(new Object[] {prefix + i, prefix + target});
            }
        }
        database.batchUpdate("INSERT INTO " + probe.schema() + ".account_paid_to (source_id, target_id) VALUES (?, ?)",
                payments);
        final String customer = "Generated " + run;
        insertCustomer(database, prefix + "c", customer);
        final List<Integer> owned = List.of(0, 1, 2);
        for (final int account : owned) {
            database.update("INSERT INTO " + probe.schema() + ".customer_owns (source_id, target_id) VALUES (?, ?)",
                    prefix + "c", prefix + account);
        }
        database.execute("ANALYZE " + probe.schema() + ".account_paid_to");
        database.execute("ANALYZE " + probe.schema() + ".account");
        REPORT.append("\n## Generated graph\n\n").append(ACCOUNTS).append(" accounts, ").append(payments.size())
                .append(" payments (").append(PAYMENTS_PER_ACCOUNT)
                .append(" random targets each, so cycles everywhere), the customer owns 3 accounts; median of ")
                .append(RUNS).append(" runs through the gateway, after one warm-up.\n\n")
                .append("| Path | Rows | Reached set (ms) | Paths with CYCLE (ms) |\n|---|---|---|---|\n");
        final Map<String, Object> parameters = Map.of("name", customer);
        for (final Integer maximum : new Integer[] {2, 4, 6, 8, null}) {
            final String length = maximum == null ? "*" : "*1.." + maximum;
            final GraphPattern pattern = cypher.parse("MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)"
                    + "-[:paidTo" + length + "]->(b:Account) RETURN DISTINCT b.accountNumber", parameters);
            final List<String> expected = breadthFirst(paidTo, owned, maximum).stream().map(i -> prefix + i)
                    .sorted().toList();
            final long set = time(pattern, RecursiveSql.Form.REACHED_SET, expected);
            // Every path without a repeated account grows as degree^depth: measured only while it stays small.
            final String paths = maximum != null && Math.pow(PAYMENTS_PER_ACCOUNT, maximum) * owned.size() <= 2_000_000
                    ? String.valueOf(time(pattern, RecursiveSql.Form.PATHS, expected)) : "not run (too many paths)";
            REPORT.append("| `-[:paidTo").append(length).append("]->` | ").append(expected.size()).append(" | ")
                    .append(set).append(" | ").append(paths).append(" |\n");
        }
        final GraphPattern unbounded = cypher.parse("MATCH (c:Customer {fullName: $name})-[:owns]->(a:Account)"
                + "-[:paidTo*]->(b:Account) RETURN DISTINCT b.accountNumber", parameters);
        final RecursiveSql.Statement statement = sql.translate(unbounded, RecursiveSql.Form.REACHED_SET);
        REPORT.append("\nThe reached set's statement:\n\n```sql\n").append(statement.sql()).append("\n```\n");
        final List<String> plan = database.queryForList("EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) " + statement.sql(),
                String.class, statement.parameters().toArray());
        REPORT.append("\nIts plan on the database:\n\n```text\n").append(String.join("\n", plan)).append("\n```\n");
    }

    private static long time(final GraphPattern pattern, final RecursiveSql.Form form, final List<String> expected) {
        assertThat(answer(pattern, form)).as("%s", form).isEqualTo(expected);
        final long[] times = new long[RUNS];
        for (int i = 0; i < RUNS; i++) {
            final long started = System.nanoTime();
            answer(pattern, form);
            times[i] = (System.nanoTime() - started) / 1_000_000;
        }
        Arrays.sort(times);
        return times[RUNS / 2];
    }

    /** The accounts reached from the start in one to {@code maximum} payments, any number when it is null. */
    private static Set<Integer> breadthFirst(final Map<Integer, Set<Integer>> paidTo, final List<Integer> start,
            final Integer maximum) {
        final Set<Integer> reached = new HashSet<>();
        Set<Integer> frontier = new HashSet<>(start);
        for (int depth = 1; !frontier.isEmpty() && (maximum == null || depth <= maximum); depth++) {
            final Set<Integer> next = new HashSet<>();
            frontier.forEach(account -> next.addAll(paidTo.get(account)));
            // An account reached at a smaller depth was expanded then, with more hops left.
            next.removeAll(reached);
            reached.addAll(next);
            frontier = next;
        }
        return reached;
    }

    // ---- set-up ----

    private static void insertCustomer(final JdbcTemplate jdbc, final String customerId, final String fullName) {
        jdbc.update("INSERT INTO " + probe.schema() + ".customer (customer_id, full_name) VALUES (?, ?)", customerId,
                fullName);
    }

    private static void link(final String table, final String source, final String target) {
        gateway.update("INSERT INTO " + probe.schema() + "." + table + " (source_id, target_id) VALUES (?, ?)",
                id(source), id(target));
    }

    private static Concept aggregate(final String name, final String identity, final List<Attribute> attributes,
            final List<Relationship> relations) {
        return new Concept(name, "com.example.probe." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), attributes, relations, List.of(), false);
    }

    private static Attribute text(final String name) {
        return new Attribute(name, Datatype.TEXT, false);
    }
}

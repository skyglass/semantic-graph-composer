package net.skycomposer.moneytrail.gateway;

import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.model.Names;

/**
 * Money Trail on a test schema of the gateway: its tables and graph from the demo's compiled semantic model, the seed
 * data, and the questions. Rows go through `sgc-jdbc`; the graph through the gateway's PostgreSQL protocol until
 * `sgc-jdbc` binds Apache AGE's parameter map (OI-13).
 */
public final class MoneyTrailBank {
    /** The semantic model the annotation processor compiled from the demo's annotated classes. */
    public static final SemanticModel MODEL = SemanticModels.load(MoneyTrailBank.class.getClassLoader());

    private final TestSchema schema;
    private final JdbcTemplate rows;
    private final JdbcTemplate graph;
    private final SemanticGraphTemplate overSql;
    private final SemanticGraphTemplate overGraph;

    /** @param schema the test schema of the bank */
    public MoneyTrailBank(final TestSchema schema) {
        this.schema = schema;
        this.rows = new JdbcTemplate(schema.dataSource());
        this.graph = new JdbcTemplate(schema.postgresqlDataSource());
        this.overSql = new SemanticGraphTemplate(this.rows, translator());
        this.overGraph = new SemanticGraphTemplate(this.graph, translator());
    }

    private SemanticGraphTranslator translator() {
        return new SemanticGraphTranslator(MODEL, new PostgresqlDatabase(), Optional.of(this.schema.schema()),
                this.schema.graph());
    }

    /**
     * Applies the migration the build generated from the bank's semantic model with Flyway, through the gateway, and
     * creates the property graph; opening it again changes nothing.
     *
     * @return the number of migrations applied
     */
    public int open() {
        final int applied = SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                MoneyTrailBank.class.getClassLoader()).migrationsExecuted;
        this.overGraph.createGraphSchema();
        return applied;
    }

    /**
     * @param customer the customer's identity
     * @return the accounts the customer's accounts paid directly, from the native query {@code accounts-paid-by}
     */
    public List<String> paidByNatively(final String customer) {
        return this.overSql.nativeQuery("accounts-paid-by", Map.of("customer", customer)).stream()
                .map(row -> String.valueOf(row.get("account_number"))).toList();
    }

    /** @return the bank's tables */
    public List<String> tables() {
        return this.rows.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = ?",
                String.class, this.schema.schema());
    }

    /**
     * Opens a personal account for a customer.
     *
     * @param customer the customer's full name, also their identity here
     * @param account  the account number
     */
    public void owns(final String customer, final String account) {
        account(account);
        this.rows.update("INSERT INTO " + table("customer") + " (customer_id, full_name) VALUES (?, ?)"
                + " ON CONFLICT DO NOTHING", customer, customer);
        this.rows.update("INSERT INTO " + table("customer_owns") + " (source_id, target_id) VALUES (?, ?)", customer,
                account);
        cypher("MERGE (c:Customer {customerId: $customer, fullName: $customer}) WITH c"
                + " MATCH (a:Account {accountNumber: $account}) CREATE (c)-[:OWNS]->(a)", customer, account);
    }

    /**
     * Records that one account paid money to another.
     *
     * @param source the paying account
     * @param target the receiving account
     */
    public void paid(final String source, final String target) {
        account(source);
        account(target);
        this.rows.update("INSERT INTO " + table("account_paid_to") + " (source_id, target_id) VALUES (?, ?)", source,
                target);
        cypher("MATCH (s:Account {accountNumber: $customer}), (t:Account {accountNumber: $account})"
                + " CREATE (s)-[:PAID_TO]->(t)", source, target);
    }

    /**
     * @param customer the customer's full name
     * @return the question "which accounts received money from the customer?"
     */
    public static SemanticQuery receivedMoneyFrom(final String customer) {
        return SemanticQuery.from("Customer").where("fullName", customer).follow("owns").follow("paidTo")
                .select("accountNumber");
    }

    /**
     * @param query the question
     * @return its account numbers answered from SQL
     */
    public List<String> fromSql(final SemanticQuery query) {
        return accounts(this.overSql.query(query));
    }

    /**
     * @param query the question
     * @return its account numbers answered from the graph, without Apache AGE's quotes
     */
    public List<String> fromGraph(final SemanticQuery query) {
        return accounts(this.overGraph.queryGraph(query)).stream()
                .map(value -> value.startsWith("\"") && value.endsWith("\"") ? value.substring(1, value.length() - 1)
                        : value)
                .toList();
    }

    private void account(final String account) {
        final int created = this.rows.update("INSERT INTO " + table("account") + " (account_number, kind)"
                + " VALUES (?, 'personal') ON CONFLICT DO NOTHING", account);
        if (created == 1) {
            cypher("CREATE (:Account {accountNumber: $account, kind: 'personal'})", "", account);
        }
    }

    private void cypher(final String statement, final String customer, final String account) {
        // Names and numbers go in Apache AGE's parameter map, never into the statement.
        this.graph.queryForList("SELECT * FROM ag_catalog.cypher('" + this.schema.graph() + "', $$ " + statement
                + " $$, ?) AS (v ag_catalog.agtype)", new SqlParameterValue(Types.OTHER, "{\"customer\": \""
                        + customer + "\", \"account\": \"" + account + "\"}"));
    }

    private String table(final String name) {
        return this.schema.schema() + "." + name;
    }

    private static List<String> accounts(final List<Map<String, Object>> rows) {
        return rows.stream().map(row -> String.valueOf(row.get("accountNumber"))).sorted().toList();
    }
}

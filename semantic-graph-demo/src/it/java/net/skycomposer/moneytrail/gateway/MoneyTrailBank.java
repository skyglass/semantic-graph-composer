package net.skycomposer.moneytrail.gateway;

import static org.awaitility.Awaitility.await;


import java.sql.Types;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.SqlParameterValue;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.spring.ConnectionKind;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.moneytrail.Account;
import net.skycomposer.moneytrail.Booking;
import net.skycomposer.moneytrail.Customer;
import net.skycomposer.moneytrail.Transfer;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.spring.SemanticGraphTransactionManager;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
import net.skycomposer.semanticgraph.model.Names;

/**
 * Money Trail on a test schema of the gateway: its tables and graph from the demo's compiled semantic model, the seed
 * data, and the questions. Rows go through `sgc-jdbc`; the graph through the gateway's PostgreSQL protocol until
 * `sgc-jdbc` binds Apache AGE's parameter map (OI-13).
 */
public final class MoneyTrailBank {
    /** The semantic model the annotation processor compiled from the demo's annotated classes. */
    public static final SemanticModel MODEL = SemanticModels.load(MoneyTrailBank.class.getClassLoader());

    /** The parameters of every report: months in UTC, and the name of an account without a beneficial owner. */
    private static final Map<String, Object> REPORT_PARAMETERS = Map.of("zone", "UTC", "noOwner", "no owner");

    private final TestSchema schema;
    private final SemanticModel model;
    private final JdbcTemplate rows;
    private final JdbcTemplate graph;
    private final SemanticGraphTemplate overSql;
    private final SemanticGraphTemplate overGraph;
    private final SemanticGraphRepositories repositories;
    private final TransactionTemplate transaction;

    /** @param schema the test schema of the bank */
    public MoneyTrailBank(final TestSchema schema) {
        this(schema, MODEL);
    }

    /**
     * @param schema the test schema of the bank
     * @param model  the semantic model its questions are translated from, such as an earlier release's, so a client
     *               of that release asks them
     */
    public MoneyTrailBank(final TestSchema schema, final SemanticModel model) {
        this(schema, model, net.skycomposer.semanticgraph.sql.spi.SqlDatabase.SCHEMA_GENERATION);
    }

    private MoneyTrailBank(final TestSchema schema, final SemanticModel model, final int schemaGeneration) {
        this.schema = schema;
        this.model = model;
        this.rows = new JdbcTemplate(MoneyTrailConnection.rows(schema));
        // One data source for the transaction and the repositories, so their saves join the one Spring transaction.
        final DataSource gateway = MoneyTrailConnection.repositories(schema);
        this.graph = new JdbcTemplate(gateway);
        this.overSql = new SemanticGraphTemplate(this.rows, translator());
        this.overGraph = new SemanticGraphTemplate(this.graph, translator());
        // Accounts and transfers are written asynchronously: through the gateway's PostgreSQL protocol (RI-10).
        this.repositories = new SemanticGraphRepositories(gateway, model, new PostgresqlDatabase(),
                Optional.of(schema.schema()), Account.class, Customer.class, Transfer.class)
                .schemaGeneration(schemaGeneration).connection("");
        this.transaction = new TransactionTemplate(new SemanticGraphTransactionManager(gateway));
    }

    /**
     * @param schema  the test schema of the bank
     * @param release the release whose semantic model the client writes and asks with, such as "1"
     * @return the bank as a client of that release sees it
     */
    public static MoneyTrailBank atRelease(final TestSchema schema, final String release) {
        final tools.jackson.databind.JsonNode released = releasedModel(release);
        // A client of release 1 writes to release 1's schema, of the first generation: it has no event tables.
        final MoneyTrailBank bank = new MoneyTrailBank(schema, net.skycomposer.semanticgraph.model.SemanticModelJson
                .read(released.get("model").toString()), released.hasNonNull("schemaGeneration")
                        ? released.get("schemaGeneration").asInt() : 1);
        bank.repositories.guardVersions();
        return bank;
    }

    private static tools.jackson.databind.JsonNode releasedModel(final String release) {
        final String version = "1." + (Integer.parseInt(release) - 1);
        try (java.io.InputStream in = MoneyTrailBank.class.getClassLoader().getResourceAsStream(
                "META-INF/semantic-graph/releases/model-" + version + ".json")) {
            return tools.jackson.databind.json.JsonMapper.builder().build().readTree(in);
        } catch (final java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    /**
     * Opens a personal account with money on it.
     *
     * @param account the account number
     * @param balance the money it holds
     */
    public void open(final String account, final int balance) {
        accounts().save(Account.open(account, "personal", BigDecimal.valueOf(balance)));
    }

    /**
     * @param source the paying account
     * @param target the receiving account
     * @param amount the money sent
     * @return the booking of a new transfer between the accounts as they are stored
     */
    public Booking booking(final String source, final String target, final int amount) {
        return new Booking(UUID.randomUUID(), stored(source), stored(target), BigDecimal.valueOf(amount),
                Instant.now());
    }

    /**
     * Sends a booking: the transfer and both accounts in one transaction, the transfer's idempotency key with it.
     *
     * @param booking the booking
     */
    public void send(final Booking booking) {
        send(booking, this.repositories);
    }

    /**
     * Sends a booking that the gateway must start to apply within a deadline, or never.
     *
     * @param booking  the booking
     * @param deadline how long the gateway may take
     */
    public void send(final Booking booking, final Duration deadline) {
        send(booking, this.repositories.deadline(deadline));
    }

    private void send(final Booking booking, final SemanticGraphRepositories through) {
        this.transaction.executeWithoutResult(status -> {
            for (final Object change : booking.changes()) {
                if (change instanceof final Transfer transfer) {
                    through.repository(Transfer.class).save(transfer);
                } else {
                    through.<Account, String>repository(Account.class).save((Account) change);
                }
            }
        });
    }

    /**
     * Closes an account once the bank's rollout has finished, so no instance of a release before the tombstones runs:
     * its delete leaves a tombstone, which refuses every later booking on it (keep-a-deleted-aggregate-as-a-tombstone).
     *
     * @param account the account number
     * @return what became of the delete once the gateway applied it
     */
    public SaveOutcome close(final String account) {
        final SemanticGraphRepositories afterTheRollout = this.repositories.tombstones(true);
        final SemanticGraphRepository<Account, String> closing = afterTheRollout.repository(Account.class);
        final Account stored = stored(account);
        // The account registers no closing event, so the clerk's time of closing is the tombstone's deleted_at.
        final java.time.Instant closedAt = java.time.Instant.now();
        this.transaction.executeWithoutResult(status -> closing.delete(stored, closedAt));
        return afterTheRollout.awaitOutcome(closing.idempotencyKey(stored), Duration.ofSeconds(30));
    }

    /**
     * @param account an account number
     * @return whether the bank still finds it: a closed account is not found
     */
    public boolean finds(final String account) {
        return accounts().findById(account).isPresent();
    }

    /**
     * @param source   the paying account
     * @param target   the receiving account
     * @param amount   the money sent
     * @param bookedAt the moment of the booking
     * @return the booking of a new transfer at the given moment
     */
    public Booking booking(final String source, final String target, final int amount, final Instant bookedAt) {
        return new Booking(UUID.randomUUID(), stored(source), stored(target), BigDecimal.valueOf(amount), bookedAt);
    }

    /**
     * Saves a new customer without accounts.
     *
     * @param fullName the customer's full name
     */
    public void customer(final String fullName) {
        this.repositories.repository(Customer.class).save(Customer.named(fullName));
    }

    /**
     * The customer opens an account: the account (asynchronous) and the customer (synchronous) on sessions of their
     * own, until the pinned gateway has the fix of GF-1.
     *
     * @param fullName the customer's full name
     * @param account  the new account's number
     * @param kind     {@code personal} or {@code business}
     */
    public void opens(final String fullName, final String account, final String kind) {
        final SemanticGraphRepository<Customer, String> customers = this.repositories.repository(Customer.class);
        final Customer customer = customers.findById(fullName).orElseThrow();
        accounts().save(customer.opens(account, kind));
        customers.save(customer);
    }

    /**
     * The customer opens an account and is its beneficial owner, so the reports name them (G1).
     *
     * @param fullName the customer's full name, saved before
     * @param account  the new account's number
     * @param kind     {@code personal} or {@code business}
     */
    public void holds(final String fullName, final String account, final String kind) {
        final SemanticGraphRepository<Customer, String> customers = this.repositories.repository(Customer.class);
        final Customer customer = customers.findById(fullName).orElseThrow();
        accounts().save(customer.holds(account, kind));
        customers.save(customer);
    }

    /**
     * Opens an account of no customer, with no money on it.
     *
     * @param account the account number
     * @param kind    {@code personal} or {@code business}
     */
    public void openWithoutOwner(final String account, final String kind) {
        accounts().save(Account.open(account, kind, BigDecimal.ZERO));
    }

    /**
     * Books a transfer at a given moment and waits until the gateway applied it, so the next booking reads the
     * accounts' new versions.
     *
     * @param source   the paying account
     * @param target   the receiving account
     * @param amount   the money sent
     * @param bookedAt the moment of the booking
     */
    public void book(final String source, final String target, final int amount, final Instant bookedAt) {
        final Booking booking = booking(source, target, amount, bookedAt);
        send(booking);
        final SaveOutcome outcome = outcome(booking);
        if (outcome.state() != SaveOutcome.State.APPLIED) {
            throw new IllegalStateException("The booking of " + amount + " from " + source + " to " + target
                    + " was not applied: " + outcome);
        }
    }

    /**
     * @param name the native query of a report, such as {@code monthly-cash-flow}
     * @return its rows, read through the gateway
     */
    public List<Map<String, Object>> report(final String name) {
        return this.overSql.nativeQuery(name, REPORT_PARAMETERS);
    }

    /**
     * @param name        the native query of a report
     * @param sessionZone the time zone of the session that reads it, such as {@code Asia/Tokyo}
     * @return its rows, read through the gateway on one session in that time zone
     */
    public List<Map<String, Object>> report(final String name, final String sessionZone) {
        final String zone = java.time.ZoneId.of(sessionZone).getId();
        try (java.sql.Connection connection = this.schema.dataSource().getConnection()) {
            try (java.sql.Statement statement = connection.createStatement()) {
                statement.execute("SET TIME ZONE '" + zone + "'");
            }
            return new SemanticGraphTemplate(new JdbcTemplate(
                    new org.springframework.jdbc.datasource.SingleConnectionDataSource(connection, true)), translator())
                    .nativeQuery(name, REPORT_PARAMETERS);
        } catch (final java.sql.SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * @param account an account number
     * @return its kind and the full names of its owners, once the gateway applied it
     */
    public Map<String, Object> ownership(final String account) {
        return await("the apply of " + account).atMost(Duration.ofSeconds(30)).until(() -> this.rows.queryForList(
                "SELECT a.kind, string_agg(c.full_name, ',') AS owners FROM " + table("account") + " a JOIN "
                        + table("customer_owns") + " o ON o.target_id = a.account_number JOIN " + table("customer")
                        + " c ON c.customer_id = o.source_id WHERE a.account_number = ? GROUP BY a.kind", account),
                found -> !found.isEmpty()).getFirst();
    }

    /**
     * @param transferId a transfer's identity
     * @return its trail: the rows of its recorded events, oldest first
     */
    public List<Map<String, Object>> trail(final UUID transferId) {
        return this.rows.queryForList("SELECT " + Names.EVENT_TYPE_COLUMN + ", " + Names.RECORDED_BY_COLUMN + ", "
                + Names.RECORDED_AT_COLUMN + " FROM " + table("transfer_event") + " WHERE transfer_id = ? ORDER BY "
                + Names.AGGREGATE_VERSION_COLUMN + ", " + Names.SEQUENCE_COLUMN, transferId);
    }

    /** @return the login the bank's client connects with */
    public String login() {
        return this.schema.schema();
    }

    /**
     * @param booking a booking the bank sent
     * @return what became of it once the gateway applied it, or pending after 30 seconds
     */
    public SaveOutcome outcome(final Booking booking) {
        // On the database's own driver the save was synchronous: it threw, or its commit applied it (ADR-53).
        if (this.repositories.connectionKind() == ConnectionKind.DATABASE) {
            return SaveOutcome.APPLIED;
        }
        // The transfer is the booking's first save, so its key is the transaction's (ADR-35).
        return this.repositories.awaitOutcome(WriteMarker.idempotencyKey("Transfer", booking.transferId(), 1),
                Duration.ofSeconds(30));
    }

    /**
     * @param account an account number
     * @return the money it holds once the gateway applied the account's saves, as far as the given balance shows
     */
    public BigDecimal balance(final String account) {
        return stored(account).balance();
    }

    private Account stored(final String account) {
        // The gateway applies an asynchronous save later; the test gateway does not let a read wait for it yet.
        return await("the apply of " + account).atMost(Duration.ofSeconds(30)).until(() -> accounts().findById(account),
                Optional::isPresent).orElseThrow();
    }

    private SemanticGraphRepository<Account, String> accounts() {
        return this.repositories.repository(Account.class);
    }

    private SemanticGraphTranslator translator() {
        return new SemanticGraphTranslator(this.model, new PostgresqlDatabase(), Optional.of(this.schema.schema()),
                this.schema.graph());
    }

    /**
     * Applies the migrations of the bank's released semantic models with Flyway, through the gateway, and
     * creates the property graph; opening it again changes nothing.
     *
     * @return the number of migrations applied
     */
    public int open() {
        final int applied = SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                MoneyTrailBank.class.getClassLoader()).migrationsExecuted;
        this.overGraph.createGraphSchema();
        // A stale booking is refused when the gateway applies it (ADR-35).
        this.repositories.guardVersions();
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

    /** @return the identities of the stored transfers */
    public List<String> transfers() {
        return this.rows.queryForList("SELECT transfer_id::text FROM " + table("transfer"), String.class);
    }

    /**
     * @param prefix the start of account numbers
     * @return the numbers of the stored accounts that start with it
     */
    public List<String> accountsStartingWith(final String prefix) {
        return this.rows.queryForList("SELECT account_number FROM " + table("account") + " WHERE account_number LIKE ?",
                String.class, prefix + "%");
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

    /** @return the warnings the bank's repositories gave at start, such as W-SGR-SPR-1 on the database's own driver */
    public List<String> warnings() {
        return this.repositories.warnings();
    }
}

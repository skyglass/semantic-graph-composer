package net.skycomposer.semanticgraph.gateway.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The glue of {@code domain-event-recorder} on a real gateway: each scenario gets a schema of its own with the tables
 * of Money Trail's accounts and transfers and their event tables, and two client instances, each on one session of the
 * gateway's PostgreSQL protocol with the scenario's own login.
 */
public class DomainEventRecorderSteps {
    private static final Duration APPLIED = Duration.ofSeconds(30);
    private static final Instant BOOKED = Instant.parse("2026-12-18T10:00:00Z");
    /** The login the test gateway applies asynchronous writes with. */
    private static final String APPLY_LOGIN = "sgc_apply";

    private static GatewayEnvironment gateway;

    private TestSchema schema;
    private SemanticModel model;
    private SingleConnectionDataSource first;
    private SingleConnectionDataSource second;
    private SemanticGraphRepositories firstInstance;
    private SemanticGraphRepositories secondInstance;
    private final Map<String, Account> loaded = new LinkedHashMap<>();
    private final Map<String, String> keys = new LinkedHashMap<>();
    private final Map<String, Account> before = new LinkedHashMap<>();
    private String otherKey;

    @BeforeAll
    public static void leaseTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    /** Names the log of the gateway a failed scenario used, so its cause is one file away. */
    @After(order = Integer.MAX_VALUE)
    public void nameTheGatewayLog(final Scenario scenario) {
        if (scenario.isFailed()) {
            scenario.log("The log of the gateway this scenario used: " + gateway.log());
        }
    }

    @AfterAll
    public static void releaseTheGateway() {
        GatewayEnvironment.release();
    }

    @Before
    public void createMoneyTrail() throws SQLException {
        this.schema = gateway.isolated("events");
        this.model = EventModels.moneyTrail();
        this.first = new SingleConnectionDataSource(this.schema.postgresqlDataSource().getConnection(), true);
        this.second = new SingleConnectionDataSource(this.schema.postgresqlDataSource().getConnection(), true);
        new SemanticGraphTemplate(new JdbcTemplate(this.first), new SemanticGraphTranslator(this.model,
                new PostgresqlDatabase(), Optional.of(this.schema.schema()), this.schema.graph()))
                .createRelationalSchema();
        this.firstInstance = instance(this.first);
        this.secondInstance = instance(this.second);
    }

    @After
    public void closeTheSessions() {
        this.first.destroy();
        this.second.destroy();
    }

    @Given("the accounts {string} holding {int} and {string} holding {int}")
    public void accounts(final String source, final int sourceBalance, final String target, final int targetBalance) {
        accounts(this.firstInstance).save(new Account(source, sourceBalance));
        accounts(this.firstInstance).save(new Account(target, targetBalance));
        awaitAccount(source, 1);
        awaitAccount(target, 1);
    }

    // [at -> scn~analytics.domain-event-recorder-records-the-events-of-a-change-with-the-change~1]
    // [itest -> dsn~events-recorded-with-their-change~1]
    @When("the client application books the transfer {string} of {int} from {string} to {string} at {string}")
    public void books(final String transfer, final int amount, final String source, final String target,
            final String at) {
        book(this.firstInstance, this.first, transfer, amount, find(source), find(target), Instant.parse(at));
    }

    @Then("the event {string} of the transfer {string} is recorded once, in the transaction of the booking")
    public void recordedWithTheBooking(final String event, final String transfer) {
        assertThat(this.firstInstance.awaitOutcome(this.keys.get(transfer), APPLIED)).isEqualTo(SaveOutcome.APPLIED);
        assertThat(events("transfer", "transfer_id", transfer)).singleElement().satisfies(row -> assertThat(
                row.get("event_type")).isEqualTo(event));
        assertThat(jdbc().queryForObject("SELECT version FROM " + table("transfer") + " WHERE transfer_id = ?",
                Long.class, transfer)).isEqualTo(1L);
    }

    @Then("it has the event version {int}, the aggregate version {int}, and the recording time {string}")
    public void hasVersionsAndTime(final int eventVersion, final int aggregateVersion, final String at) {
        final Map<String, Object> row = events("transfer", "transfer_id", List.copyOf(this.keys.keySet()).getLast())
                .getFirst();
        assertThat(((Number) row.get("event_version")).intValue()).isEqualTo(eventVersion);
        assertThat(((Number) row.get("aggregate_version")).longValue()).isEqualTo(aggregateVersion);
        assertThat(((Number) row.get("sequence")).intValue()).isOne();
        assertThat(((Timestamp) row.get("recorded_at")).toInstant()).isEqualTo(Instant.parse(at));
    }

    @Given("the client application booked the transfer {string} of {int} from {string} to {string} and its answer was lost")
    public void bookedAndLost(final String transfer, final int amount, final String source, final String target) {
        accounts(source, 100, target, 0);
        this.before.put(source, copy(find(source)));
        this.before.put(target, copy(find(target)));
        book(this.firstInstance, this.first, transfer, amount, find(source), find(target), BOOKED);
    }

    // [at -> scn~analytics.domain-event-recorder-records-a-resent-change-once~1]
    @When("it sends the same booking again")
    public void sendsAgain() {
        // The client knows only what it sent: the same transfer and the accounts at the versions it loaded.
        final String transfer = List.copyOf(this.keys.keySet()).getLast();
        final List<Account> sent = List.copyOf(this.before.values());
        book(this.firstInstance, this.first, transfer, 30, copy(sent.get(0)), copy(sent.get(1)), BOOKED);
    }

    @Then("the event {string} of the transfer {string} is recorded once")
    public void recordedOnce(final String event, final String transfer) {
        assertThat(this.firstInstance.awaitOutcome(this.keys.get(transfer), APPLIED)).isEqualTo(SaveOutcome.APPLIED);
        assertThat(events("transfer", "transfer_id", transfer)).singleElement().satisfies(row -> assertThat(
                row.get("event_type")).isEqualTo(event));
    }

    @Given("the event {string} of the transfer {string} at the aggregate version {int} is recorded")
    public void eventRecorded(final String event, final String transfer, final int version) {
        accounts("MT-01", 100, "MT-02", 0);
        book(this.firstInstance, this.first, transfer, 30, find("MT-01"), find("MT-02"), BOOKED);
        recordedOnce(event, transfer);
    }

    // [at -> scn~analytics.domain-event-recorder-refuses-a-second-row-of-the-same-event~1]
    @When("another transaction records the same event of {string} at the aggregate version {int}")
    public void recordsTheSameEventAgain(final String transfer, final int version) throws SQLException {
        // No method of the library writes an event without its change, so the other transaction is plain SQL.
        // Its key names the account it changes, at a version that account never reaches, so its outcome waits for the
        // gateway's answer.
        this.otherKey = "Account:MT-02:3";
        try (Connection connection = this.schema.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.executeUpdate(WriteMarker.asynchronous(Optional.of(this.otherKey)) + "UPDATE "
                    + table("account") + " SET balance = balance + 1 WHERE account_number = 'MT-02'");
            statement.executeUpdate("INSERT INTO " + table("transfer_event") + " (transfer_id, aggregate_version, "
                    + "sequence, event_type, event_version, recorded_at, recorded_by, payload) VALUES ('" + transfer
                    + "', " + version + ", 1, 'MoneyTransferred', 1, now(), current_user, '{}')");
            connection.commit();
        }
    }

    @Then("the gateway refuses that transaction when it applies it, with {string} and the SQLSTATE {string}")
    public void refusedWithTheSqlState(final String code, final String sqlState) {
        // SHOW GATEWAY OUTCOME answers a dead letter's SQLSTATE, never the database's message, which names the table.
        final SaveOutcome outcome = this.firstInstance.awaitOutcome(this.otherKey, APPLIED);
        assertThat(outcome.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(outcome.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(outcome.refusal().orElseThrow().getMessage()).contains(this.otherKey, "SQLSTATE " + sqlState);
    }

    @Then("none of its writes takes effect")
    public void noneOfItsWrites() {
        assertThat(find("MT-02").balance).isEqualByComparingTo(BigDecimal.valueOf(30));
        assertThat(events("transfer", "transfer_id", "t-1")).hasSize(1);
    }

    @Given("two instances loaded the account {string} at version {int}")
    public void twoInstancesLoaded(final String account, final int version) {
        accounts(account, 100, "MT-02", 0);
        this.loaded.put("first", accounts(this.firstInstance).findById(account).orElseThrow());
        this.loaded.put("second", accounts(this.secondInstance).findById(account).orElseThrow());
        assertThat(this.loaded.values()).allSatisfy(copy -> assertThat(copy.version).isEqualTo(version));
    }

    @Given("the first instance booked the transfer {string} from {string}")
    public void firstBooked(final String transfer, final String account) {
        book(this.firstInstance, this.first, transfer, 10, this.loaded.get("first"), find("MT-02"), BOOKED);
        assertThat(this.firstInstance.awaitOutcome(this.keys.get(transfer), APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    // [at -> scn~analytics.domain-event-recorder-records-nothing-for-a-refused-change~1]
    @When("the second instance books the transfer {string} from {string} at the version it loaded")
    public void secondBooks(final String transfer, final String account) {
        book(this.secondInstance, this.second, transfer, 10, this.loaded.get("second"), accounts(
                this.secondInstance).findById("MT-02").orElseThrow(), BOOKED);
    }

    @Then("the booking of {string} is refused with {string}")
    public void bookingRefused(final String transfer, final String code) {
        final SaveOutcome outcome = this.secondInstance.awaitOutcome(this.keys.get(transfer), APPLIED);
        assertThat(outcome.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(outcome.refusal().orElseThrow().code()).isEqualTo(code);
    }

    @Then("no event of the transfer {string} is recorded")
    public void noEvent(final String transfer) {
        assertThat(events("transfer", "transfer_id", transfer)).isEmpty();
    }

    @Given("the account {string} holding {int} at version {int}")
    public void account(final String account, final int balance, final int version) {
        accounts(this.firstInstance).save(new Account(account, balance));
        assertThat(awaitAccount(account, version).version).isEqualTo(version);
    }

    // [at -> scn~analytics.domain-event-recorder-records-the-closing-event-of-a-deleted-aggregate~1]
    @When("the client application closes the account {string}")
    public void closes(final String account) {
        final Account closing = find(account);
        closing.registerEvent(new AccountClosed(account, BOOKED));
        new TransactionTemplate(new DataSourceTransactionManager(this.first)).executeWithoutResult(status ->
                accounts(this.firstInstance).delete(closing));
    }

    @Then("the event {string} of the account {string} is recorded at the aggregate version {int}")
    public void closingRecorded(final String event, final String account, final int version) {
        final List<Map<String, Object>> rows = await("the event of " + account).atMost(APPLIED).until(() -> events(
                "account", "account_number", account), found -> !found.isEmpty());
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.get("event_type")).isEqualTo(event);
            assertThat(((Number) row.get("aggregate_version")).longValue()).isEqualTo(version);
        });
    }

    @Then("the account {string} is no longer stored")
    public void noLongerStored(final String account) {
        assertThat(accounts(this.firstInstance).findById(account)).isEmpty();
    }

    @Given("the client application connects with its own login")
    public void ownLogin() throws SQLException {
        assertThat(this.first.getConnection().getMetaData().getUserName()).isEqualTo(this.schema.schema());
    }

    // [at -> scn~analytics.domain-event-recorder-records-each-event-as-a-provenance-activity~1]
    @When("it books the transfer {string} with asynchronous writes, which the gateway applies with its own login")
    public void booksAsynchronously(final String transfer) {
        accounts("MT-01", 100, "MT-02", 0);
        book(this.firstInstance, this.first, transfer, 30, find("MT-01"), find("MT-02"), BOOKED);
        assertThat(this.firstInstance.awaitOutcome(this.keys.get(transfer), APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    @Then("the event {string} of {string} is a prov:Activity associated with the client's login, not with the gateway's apply login")
    public void associatedWithTheClient(final String event, final String transfer) {
        assertThat(events("transfer", "transfer_id", transfer)).singleElement().satisfies(row -> {
            assertThat(row.get("event_type")).isEqualTo(event);
            assertThat(row.get("recorded_by")).isEqualTo(this.schema.schema()).isNotEqualTo(APPLY_LOGIN);
        });
    }

    @Then("the transfer {string} was generated by that activity")
    public void generatedBy(final String transfer) {
        final long version = jdbc().queryForObject("SELECT version FROM " + table("transfer")
                + " WHERE transfer_id = ?", Long.class, transfer);
        assertThat(events("transfer", "transfer_id", transfer)).singleElement().satisfies(row -> assertThat(
                ((Number) row.get("aggregate_version")).longValue()).isEqualTo(version));
    }

    private void book(final SemanticGraphRepositories instance, final DataSource session, final String transferId,
            final int amount, final Account source, final Account target, final Instant at) {
        final Transfer transfer = new Transfer(transferId, source.accountNumber, target.accountNumber, amount, at);
        transfer.registerEvent(new MoneyTransferred(transferId, source.accountNumber, target.accountNumber,
                BigDecimal.valueOf(amount), at));
        new TransactionTemplate(new DataSourceTransactionManager(session)).executeWithoutResult(status -> {
            instance.repository(Transfer.class).save(transfer);
            source.balance = source.balance.subtract(BigDecimal.valueOf(amount));
            accounts(instance).save(source);
            target.balance = target.balance.add(BigDecimal.valueOf(amount));
            accounts(instance).save(target);
        });
        this.keys.put(transferId, instance.<Transfer, String>repository(Transfer.class).idempotencyKey(transfer));
    }

    private SemanticGraphRepositories instance(final DataSource session) {
        return new SemanticGraphRepositories(session, this.model, new PostgresqlDatabase(), Optional.of(
                this.schema.schema()), Account.class, Transfer.class).guardVersions();
    }

    private Account find(final String account) {
        return accounts(this.firstInstance).findById(account).orElseThrow();
    }

    private Account awaitAccount(final String account, final long version) {
        return await("version " + version + " of " + account).atMost(APPLIED).until(() -> accounts(
                this.firstInstance).findById(account), found -> found.isPresent() && found.get().version >= version)
                .orElseThrow();
    }

    private static Account copy(final Account account) {
        final Account copy = new Account(account.accountNumber, 0);
        copy.balance = account.balance;
        copy.version = account.version;
        return copy;
    }

    private List<Map<String, Object>> events(final String aggregate, final String identity, final String value) {
        return jdbc().queryForList("SELECT * FROM " + table(aggregate + "_event") + " WHERE " + identity
                + " = ? ORDER BY aggregate_version, sequence", value);
    }

    private static SemanticGraphRepository<Account, String> accounts(final SemanticGraphRepositories instance) {
        return instance.repository(Account.class);
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(this.first);
    }

    private String table(final String name) {
        return this.schema.schema() + "." + name;
    }
}

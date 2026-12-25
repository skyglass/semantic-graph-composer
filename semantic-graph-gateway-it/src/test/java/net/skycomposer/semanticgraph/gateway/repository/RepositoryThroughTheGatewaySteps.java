package net.skycomposer.semanticgraph.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.spring.SemanticGraphTransactionManager;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The glue of {@code aggregate-repository} and {@code idempotent-asynchronous-writer} on a real gateway: each scenario
 * gets a schema of its own with the tables of its aggregates, and one session of the gateway's PostgreSQL protocol,
 * the one on which it reads its markers (RI-10).
 */
public class RepositoryThroughTheGatewaySteps {
    private static final Duration APPLIED = Duration.ofSeconds(30);

    private static GatewayEnvironment gateway;

    private TestSchema schema;
    private RecordingDataSource session;
    private final Map<String, Concept> concepts = new LinkedHashMap<>();
    private SemanticGraphRepositories repositories;
    private Customer copy;
    private Payment sent;
    private SemanticGraphException refused;
    private SaveOutcome outcome;
    private RecordingDataSource otherSession;
    private SemanticGraphRepositories otherRepositories;
    private SemanticModel model;
    private final Map<String, Wallet> loaded = new LinkedHashMap<>();
    private final Map<String, String> keys = new LinkedHashMap<>();
    private String sqlState;
    private Wallet deleting;
    private Instant deletedAt;

    /** The time a deletion of the scenarios chose once, as the application's clock would. */
    private static final Instant DELETED_AT = Instant.parse("2026-12-22T09:00:00Z");

    /** The system property a suite sets to run the scenarios on the database's own driver (ADR-53). */
    static final String CONNECTION = "semantic-graph.it.connection";

    /**
     * @param schema a test schema
     * @return its data source on the connection of the running suite: the gateway's PostgreSQL protocol, or the
     *         database's own driver when the suite runs the scenarios of both connections there
     */
    static javax.sql.DataSource connection(final TestSchema schema) {
        return "database".equals(System.getProperty(CONNECTION)) ? schema.databaseDataSource()
                : schema.postgresqlDataSource();
    }

    /** @return the gateway leased for the scenarios of this package */
    static GatewayEnvironment gateway() {
        return gateway;
    }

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
    public void openASession() throws SQLException {
        this.schema = gateway.isolated("repository");
        this.session = new RecordingDataSource(connection(this.schema));
    }

    @After
    public void closeTheSession() {
        this.session.close();
        if (this.otherSession != null) {
            this.otherSession.close();
        }
    }

    @Given("the aggregates {string} and {string} with asynchronous writes")
    public void paymentsAndWallets(final String payment, final String wallet) throws SQLException {
        assertThat(List.of(payment, wallet)).containsExactly("Payment", "Wallet");
        add(RepositoryModels.payment("paymentId", "amount", Datatype.DECIMAL));
        add(RepositoryModels.wallet());
        this.otherSession = new RecordingDataSource(connection(this.schema));
        this.otherRepositories = new SemanticGraphRepositories(this.otherSession.dataSource(),
                this.model, new PostgresqlDatabase(), Optional.of(this.schema.schema()), Wallet.class,
                Payment.class).guardVersions();
    }

    @Given("the wallet {string} holds {int}")
    public void walletHolds(final String wallet, final int balance) {
        wallets(this.repositories).save(new Wallet(wallet, balance));
        assertThat(awaitWallet(wallet, 1).balance).isEqualByComparingTo(BigDecimal.valueOf(balance));
    }

    @Given("two instances loaded the wallet {string} at version {int}")
    public void twoInstancesLoaded(final String wallet, final int version) {
        this.loaded.put("first", wallets(this.repositories).findById(wallet).orElseThrow());
        this.loaded.put("second", wallets(this.otherRepositories).findById(wallet).orElseThrow());
        assertThat(this.loaded.values()).allSatisfy(copy -> assertThat(copy.version).isEqualTo(version));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-stale-asynchronous-save-when-the-gateway-applies-it~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @When("the first instance pays {int} from {string} with the payment {string}, and then the second pays {int} with the payment {string}")
    public void bothPay(final int first, final String wallet, final String firstPayment, final int second,
            final String secondPayment) {
        pay(this.repositories, this.session, this.loaded.get("first"), firstPayment, first);
        assertThat(this.repositories.awaitOutcome(this.keys.get(firstPayment), APPLIED))
                .isEqualTo(SaveOutcome.APPLIED);
        pay(this.otherRepositories, this.otherSession, this.loaded.get("second"), secondPayment, second);
    }

    // [at -> scn~persistence.aggregate-repository-saves-again-after-reading-a-refused-save-again~1]
    @When("the second instance finds {string} again and pays {int} with the payment {string}")
    public void payAgain(final String wallet, final int amount, final String payment) {
        // The refused payment is the last one the second instance sent.
        final String refusedKey = List.copyOf(this.keys.values()).getLast();
        assertThat(this.otherRepositories.awaitOutcome(refusedKey, APPLIED).state())
                .isEqualTo(SaveOutcome.State.REFUSED);
        pay(this.otherRepositories, this.otherSession, wallets(this.otherRepositories).findById(wallet)
                .orElseThrow(), payment, amount);
    }

    @Then("the outcome of the payment {string} is refused with {string} naming its key")
    public void refusedOutcome(final String payment, final String code) {
        // SHOW GATEWAY OUTCOME answers a dead letter's SQLSTATE without the database's message: the guard's own.
        final SaveOutcome outcome = this.otherRepositories.awaitOutcome(this.keys.get(payment), APPLIED);
        assertThat(outcome.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(outcome.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(outcome.refusal().orElseThrow().getMessage()).contains(this.keys.get(payment),
                "applied none of its writes");
    }

    // [at -> scn~persistence.aggregate-repository-reports-a-save-that-changed-no-row~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @When("the first instance deletes {string}, and then the second pays {int} from {string} with the payment {string}")
    public void deletedThenPaid(final String wallet, final int amount, final String same, final String payment) {
        assertThat(same).isEqualTo(wallet);
        final Wallet first = this.loaded.get("first");
        wallets(this.repositories).delete(first, DELETED_AT);
        assertThat(this.repositories.awaitOutcome(WriteMarker.idempotencyKey("Wallet", wallet, first.version + 1),
                APPLIED)).isEqualTo(SaveOutcome.APPLIED);
        pay(this.otherRepositories, this.otherSession, this.loaded.get("second"), payment, amount);
    }

    @Given("their deletes remove rows, because an instance of the release before theirs may still run")
    public void deletesRemoveRows() {
        // Before the switch, a delete removes the row, so a stale save changes no row (D4).
        this.repositories = this.repositories.tombstones(false);
        this.otherRepositories = this.otherRepositories.tombstones(false);
    }

    @Given("the application deleted {string}")
    public void deleted(final String wallet) {
        final Wallet stored = wallets(this.repositories).findById(wallet).orElseThrow();
        wallets(this.repositories).delete(stored, DELETED_AT);
        assertThat(this.repositories.awaitOutcome(WriteMarker.idempotencyKey("Wallet", wallet, stored.version + 1),
                APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    @Given("the application deleted {string} at {string}, and its answer was lost")
    public void deletedAtAndLost(final String wallet, final String at) {
        this.deleting = wallets(this.repositories).findById(wallet).orElseThrow();
        this.deletedAt = Instant.parse(at);
        wallets(this.repositories).delete(this.deleting, this.deletedAt);
    }

    // [at -> scn~persistence.aggregate-repository-takes-a-resent-deletion-once~1]
    // [itest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @When("the application sends the same deletion again")
    public void deleteAgain() {
        // The client knows only what it sent: the same wallet at the same version, deleted at the same time.
        this.session.clear();
        wallets(this.repositories).delete(this.deleting, this.deletedAt);
    }

    @Then("the gateway answers that the deletion with the key {string} was in its write log already")
    public void deletionAnsweredAsResend(final String key) {
        assertThat(this.session.statements().getFirst()).startsWith(marker(key));
        assertThat(this.session.warnings()).anySatisfy(warning -> assertThat(warning).contains("W-SGC-96",
                "in the write log", "already"));
        assertThat(this.repositories.awaitOutcome(key, APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    @Then("the tombstone of {string} keeps version {int}, deleted at {string}")
    public void tombstoneDeletedAt(final String wallet, final int version, final String at) {
        assertThat(wallets(this.repositories).findById(wallet)).isEmpty();
        final Map<String, Object> row = jdbc().queryForMap("SELECT version, deleted_at FROM " + this.schema.schema()
                + ".wallet WHERE wallet_id = ?", wallet);
        assertThat(row.get("version")).isEqualTo((long) version);
        assertThat(deletedAt(row.get("deleted_at"))).isEqualTo(Instant.parse(at));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-an-asynchronous-deletion-without-a-time~1]
    @When("the application deletes {string} with neither a closing event nor a time")
    public void deleteWithoutATime(final String wallet) {
        final Wallet found = wallets(this.repositories).findById(wallet).orElseThrow();
        this.session.clear();
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> wallets(this.repositories)
                .delete(found));
    }

    @Then("the deletion fails with {string} naming {string} and {string}, and nothing was sent")
    public void deletionFails(final String code, final String aggregate, final String identity) {
        assertThat(this.refused).as("the refusal").isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(aggregate, identity, "nothing was sent",
                "delete(aggregate, at)", "@RecordedAt");
        assertThat(this.session.statements()).isEmpty();
    }

    @Then("the wallet {string} still holds {int} at version {int}")
    public void stillHolds(final String wallet, final int balance, final int version) {
        final Wallet found = wallets(this.repositories).findById(wallet).orElseThrow();
        assertThat(found.balance).isEqualByComparingTo(BigDecimal.valueOf(balance));
        assertThat(found.version).isEqualTo(version);
    }

    private static Instant deletedAt(final Object value) {
        return value instanceof final OffsetDateTime time ? time.toInstant()
                : ((java.sql.Timestamp) value).toInstant();
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-new-aggregate-with-the-identity-of-a-deleted-one~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @When("another instance saves the new payment {string} and a new wallet {string} holding {int} in one transaction")
    public void newWalletWithADeletedIdentity(final String payment, final String wallet, final int balance) {
        final Payment paid = new Payment(payment, balance);
        new TransactionTemplate(new SemanticGraphTransactionManager(this.otherSession.dataSource()))
                .executeWithoutResult(status -> {
                    this.otherRepositories.repository(Payment.class).save(paid);
                    wallets(this.otherRepositories).save(new Wallet(wallet, balance));
                });
        this.keys.put(payment, this.otherRepositories.<Payment, String>repository(Payment.class).idempotencyKey(paid));
    }

    // [at -> scn~persistence.aggregate-repository-keeps-a-deleted-aggregate-as-a-tombstone~1]
    @Then("{string} is not found, its tombstone keeps version {int} without its balance, and the payment {string} is not stored")
    public void tombstone(final String wallet, final int version, final String payment) {
        assertThat(wallets(this.repositories).findById(wallet)).isEmpty();
        final Map<String, Object> row = jdbc().queryForMap("SELECT version, balance, deleted_at FROM "
                + this.schema.schema() + ".wallet WHERE wallet_id = ?", wallet);
        assertThat(row.get("version")).isEqualTo((long) version);
        assertThat(row.get("balance")).isNull();
        assertThat(row.get("deleted_at")).isNotNull();
        assertThat(payments().findById(payment)).isEmpty();
    }

    @Then("the outcome of the payment {string} is unchanged with {string} naming its statement {int}")
    public void unchangedOutcome(final String payment, final String code, final int statement) {
        final SaveOutcome outcome = this.otherRepositories.awaitOutcome(this.keys.get(payment), APPLIED);
        assertThat(outcome.state()).isEqualTo(SaveOutcome.State.UNCHANGED);
        assertThat(outcome.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(outcome.refusal().orElseThrow().getMessage()).contains(this.keys.get(payment),
                "statements [" + statement + "] changed no row", "reversing booking");
    }

    @Then("the payment {string} is stored, and the wallet {string} is not")
    public void paymentWithoutWallet(final String payment, final String wallet) {
        assertThat(payments().findById(payment)).isPresent();
        assertThat(wallets(this.repositories).findById(wallet)).isEmpty();
    }

    // [at -> scn~persistence.aggregate-repository-reports-an-outcome-the-gateway-does-not-answer-as-unknown~1]
    @When("the application asks for the outcome of the key {string}")
    public void asksForTheOutcome(final String key) {
        this.outcome = this.repositories.outcome(key);
    }

    @Then("the outcome is unknown")
    public void outcomeUnknown() {
        assertThat(this.outcome).isEqualTo(SaveOutcome.UNKNOWN);
    }

    // [at -> scn~persistence.aggregate-repository-refuses-the-repository-of-an-asynchronous-aggregate-without-a-version~1]
    @Given("a released model whose aggregate {string} has asynchronous writes and no version")
    public void unversioned(final String name) {
        assertThat(name).isEqualTo("Payment");
        this.model = new SemanticModel("urn:x#", "x", List.of(new Concept("Payment", Payment.class.getName(),
                ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("paymentId", Datatype.TEXT, true), List.of(
                        new Attribute("amount", Datatype.DECIMAL, false)), List.of(), List.of(), true)), List.of());
    }

    @When("the application asks for the repository of {string}")
    public void asksForTheRepository(final String name) {
        final SemanticGraphRepositories released = new SemanticGraphRepositories(this.session.dataSource(),
                this.model, new PostgresqlDatabase(), Optional.of(this.schema.schema()), Payment.class);
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> released.repository(Payment.class));
    }

    @Then("it fails with {string} naming {string} and {string}")
    public void itFails(final String code, final String aggregate, final String decision) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(aggregate, decision);
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-save-the-gateway-did-not-apply-by-its-deadline~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @When("the application pays {int} from {string} with the payment {string} under a deadline of {int} ms")
    public void payUnderADeadline(final int amount, final String wallet, final String payment, final int deadline) {
        pay(this.repositories.deadline(Duration.ofMillis(deadline)), this.session, wallets(this.repositories)
                .findById(wallet).orElseThrow(), payment, amount);
    }

    @Then("the outcome of the payment {string}, awaited without a timeout, is refused with {string} naming its key")
    public void refusedAtItsDeadline(final String payment, final String code) {
        // Without a timeout, awaitOutcome waits for the deadline and 5 s more, so it never answers pending here.
        final SaveOutcome late = this.repositories.deadline(Duration.ofMillis(1)).awaitOutcome(this.keys.get(payment));
        assertThat(late.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(late.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(late.refusal().orElseThrow().getMessage()).contains(this.keys.get(payment), "deadline passed");
    }

    @Then("the wallet {string} holds {int} at version {int}, and the payment {string} is not stored")
    public void nothingOfTheLateTransaction(final String wallet, final int balance, final int version,
            final String payment) {
        final Wallet stored = wallets(this.repositories).findById(wallet).orElseThrow();
        assertThat(stored.balance).isEqualByComparingTo(BigDecimal.valueOf(balance));
        assertThat(stored.version).isEqualTo(version);
        assertThat(payments().findById(payment)).isEmpty();
    }

    // [at -> scn~persistence.aggregate-repository-saves-again-under-a-retry-key-after-a-refusal~1]
    // [itest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Given("the application paid {int} from {string} with the payment {string} under a deadline of {int} ms, and read its refusal")
    public void paidLateAndReadTheRefusal(final int amount, final String wallet, final String payment,
            final int deadline) {
        payUnderADeadline(amount, wallet, payment, deadline);
        assertThat(this.repositories.awaitOutcome(this.keys.get(payment), APPLIED).refusal().orElseThrow().code())
                .isEqualTo("E-SGR-SPR-17");
    }

    @When("it finds {string} again and pays {int} with the payment {string} again")
    public void paysAgain(final String wallet, final int amount, final String payment) {
        pay(this.repositories, this.session, wallets(this.repositories).findById(wallet).orElseThrow(), payment,
                amount);
    }

    @Then("the payment {string} was sent under its key with the attempt {int}, and its outcome is applied")
    public void sentUnderTheRetryKey(final String payment, final int attempt) {
        assertThat(this.keys.get(payment)).isEqualTo(WriteMarker.idempotencyKey("Payment", payment, 1) + ":"
                + attempt);
        assertThat(this.repositories.awaitOutcome(this.keys.get(payment), APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    @Then("the wallet {string} holds {int} at version {int}, and the payment {string} is stored")
    public void paidOnce(final String wallet, final int balance, final int version, final String payment) {
        nothingOfTheLateTransaction(wallet, balance, version, "p-none");
        assertThat(payments().findById(payment)).isPresent();
    }

    @Then("the outcome of the payment {string} is applied")
    public void appliedOutcome(final String payment) {
        assertThat(this.otherRepositories.awaitOutcome(this.keys.get(payment), APPLIED))
                .isEqualTo(SaveOutcome.APPLIED);
    }

    @Then("the wallet {string} holds {int} at version {int}, and the payments {string} are stored, but not {string}")
    public void walletAfter(final String wallet, final int balance, final int version, final String stored,
            final String missing) {
        assertThat(awaitWallet(wallet, version).balance).isEqualByComparingTo(BigDecimal.valueOf(balance));
        assertThat(jdbc().queryForList("SELECT payment_id FROM " + table("payment") + " ORDER BY payment_id",
                String.class)).containsExactly(stored.split(", "));
        assertThat(payments().findById(missing)).isEmpty();
    }

    private void pay(final SemanticGraphRepositories instance, final RecordingDataSource from, final Wallet wallet,
            final String payment, final int amount) {
        final Payment paid = new Payment(payment, amount);
        new TransactionTemplate(new SemanticGraphTransactionManager(from.dataSource())).executeWithoutResult(status -> {
            instance.repository(Payment.class).save(paid);
            wallet.balance = wallet.balance.subtract(BigDecimal.valueOf(amount));
            wallets(instance).save(wallet);
        });
        this.keys.put(payment, instance.<Payment, String>repository(Payment.class).idempotencyKey(paid));
    }

    private Wallet awaitWallet(final String wallet, final int version) {
        return await("version " + version + " of " + wallet).atMost(APPLIED).until(() -> wallets(this.repositories)
                .findById(wallet), found -> found.isPresent() && found.get().version >= version).orElseThrow();
    }

    private static SemanticGraphRepository<Wallet, String> wallets(final SemanticGraphRepositories instance) {
        return instance.repository(Wallet.class);
    }

    @Given("the aggregate {string} with asynchronous writes, identity {string}, and attribute {string} of type {string}")
    public void payment(final String name, final String identity, final String attribute, final String type) {
        assertThat(name).isEqualTo("Payment");
        add(RepositoryModels.payment(identity, attribute, Datatype.valueOf(type)));
    }

    @Given("the aggregate {string} with identity {string}, attribute {string} of type {string}, and the relationship {string} to many {string}")
    public void customer(final String name, final String identity, final String attribute, final String type,
            final String relation, final String target) {
        assertThat(name).isEqualTo("Customer");
        add(RepositoryModels.customer(identity, attribute, Datatype.valueOf(type), relation, target));
    }

    @Given("the application saved the new payment {string} of {int} and its answer was lost")
    public void savedAndLost(final String payment, final int amount) {
        this.sent = new Payment(payment, amount);
        payments().save(new Payment(payment, amount));
    }

    @Given("the application saved the new payment {string} of {int}")
    public void saved(final String payment, final int amount) {
        payments().save(new Payment(payment, amount));
    }

    // [at -> scn~persistence.idempotent-asynchronous-writer-takes-a-resent-write-once~1]
    @When("the application sends the same save again")
    public void sendAgain() {
        // The client knows only what it sent: the same payment at the same version as before.
        this.session.clear();
        payments().save(new Payment(this.sent.paymentId, this.sent.amount.intValueExact()));
    }

    // [at -> scn~persistence.idempotent-asynchronous-writer-refuses-a-different-save-under-a-used-key~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @When("another instance saves the new payment {string} of {int}")
    public void anotherInstanceSaves(final String payment, final int amount) throws SQLException {
        // The gateway refuses it at COMMIT (E-SGC-131), which the repository commits itself here.
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> otherInstance()
                .<Payment, String>repository(Payment.class).save(new Payment(payment, amount)));
    }

    // [at -> scn~persistence.idempotent-asynchronous-writer-refuses-a-different-save-under-a-used-key-in-a-transaction~1]
    @When("another instance saves the new payment {string} of {int} in a transaction of the application")
    public void anotherInstanceSavesInATransaction(final String payment, final int amount) throws SQLException {
        final SemanticGraphRepositories other = otherInstance();
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> new TransactionTemplate(
                new SemanticGraphTransactionManager(this.otherSession.dataSource())).executeWithoutResult(status -> other
                        .<Payment, String>repository(Payment.class).save(new Payment(payment, amount))));
    }

    @Then("the save fails with {string} naming the key {string}")
    public void saveFailsNamingTheKey(final String code, final String key) {
        assertThat(this.refused).as("the refusal").isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(key, "applied none of it", "Find the aggregates again");
    }

    private SemanticGraphRepositories otherInstance() throws SQLException {
        if (this.otherSession == null) {
            this.otherSession = new RecordingDataSource(connection(this.schema));
        }
        return new SemanticGraphRepositories(this.otherSession.dataSource(), this.model, new PostgresqlDatabase(),
                Optional.of(this.schema.schema()), Customer.class, Payment.class, Wallet.class, Receipt.class, Member.class)
                .guardVersions();
    }

    @Given("the append-only aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void receipt(final String name, final String identity, final String attribute, final String type) {
        assertThat(List.of(name, identity, attribute, type)).containsExactly("Receipt", "receiptId", "amount",
                "DECIMAL");
        add(RepositoryModels.receipt(false));
    }

    @Given("the append-only aggregate {string} with asynchronous writes, identity {string}, and attribute {string} of type {string}")
    public void asynchronousReceipt(final String name, final String identity, final String attribute,
            final String type) {
        assertThat(List.of(name, identity, attribute, type)).containsExactly("Receipt", "receiptId", "amount",
                "DECIMAL");
        add(RepositoryModels.receipt(true));
    }

    @Given("the application saved the receipt {string} of {int}")
    public void savedTheReceipt(final String receipt, final int amount) {
        receipts().save(new Receipt(receipt, amount));
    }

    @Given("the application saved the receipt {string} of {int}, and the gateway applied it under the key {string}")
    public void savedAndApplied(final String receipt, final int amount, final String key) {
        final Receipt saved = receipts().save(new Receipt(receipt, amount));
        assertThat(receipts().idempotencyKey(saved)).isEqualTo(key);
        assertThat(this.repositories.awaitOutcome(key, APPLIED)).isEqualTo(SaveOutcome.APPLIED);
    }

    // [at -> scn~persistence.aggregate-repository-refuses-deleting-an-append-only-aggregate~1]
    // [itest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    @When("the application deletes the receipt {string}")
    public void deletesTheReceipt(final String receipt) {
        final Receipt found = receipts().findById(receipt).orElseThrow();
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> receipts().delete(found));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-second-append-only-aggregate-with-the-same-identity~1]
    @When("the application saves another receipt {string} of {int}")
    public void savesAnotherReceipt(final String receipt, final int amount) {
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> receipts().save(new Receipt(receipt,
                amount)));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-second-asynchronous-append-only-aggregate-under-its-used-key~1]
    @When("another instance saves another receipt {string} of {int}")
    public void anotherInstanceSavesAReceipt(final String receipt, final int amount) {
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> otherInstance()
                .<Receipt, String>repository(Receipt.class).save(new Receipt(receipt, amount)));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-changing-an-append-only-aggregate-past-the-library~1]
    @When("the application's login sets the amount of {string} to {int} with its own SQL")
    public void setsTheAmountItself(final String receipt, final int amount) throws SQLException {
        try (java.sql.Connection connection = this.session.dataSource().getConnection();
                java.sql.PreparedStatement update = connection.prepareStatement("UPDATE " + table("receipt")
                        + " SET amount = ? WHERE receipt_id = ?")) {
            update.setBigDecimal(1, BigDecimal.valueOf(amount));
            update.setString(2, receipt);
            update.executeUpdate();
        } catch (final SQLException refusal) {
            this.sqlState = refusal.getSQLState();
        }
    }

    @Given("the aggregate {string} whose {string} is one of {string} and {string}")
    public void anEnumeration(final String name, final String attribute, final String first, final String second) {
        assertThat(List.of(name, attribute)).containsExactly("Member", "tier");
        add(RepositoryModels.member(List.of(first, second)));
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-value-outside-an-enumeration~1]
    @When("the application saves the member {string} with the tier {string}")
    public void savesTheMember(final String member, final String tier) {
        this.session.clear();
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> this.repositories
                .<Member, String>repository(Member.class).save(new Member(member, tier)));
    }

    @Then("the save fails with {string} naming {string}, {string}, and the allowed values {string} and {string}")
    public void theSaveFails(final String code, final String attribute, final String value, final String first,
            final String second) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(attribute, "'" + value + "'", first + ", " + second);
    }

    @Then("no statement reached the gateway")
    public void noStatementReachedTheGateway() {
        assertThat(this.session.statements()).isEmpty();
    }

    // [at -> scn~persistence.aggregate-repository-refuses-a-value-outside-an-enumeration-past-the-library~1]
    // [itest -> dsn~enumerations-are-attributes-with-allowed-values~1]
    @When("a statement past the library inserts the member {string} with the tier {string} through the gateway")
    public void insertsTheMemberItself(final String member, final String tier) throws SQLException {
        try (java.sql.Connection connection = this.session.dataSource().getConnection();
                java.sql.PreparedStatement insert = connection.prepareStatement("INSERT INTO " + table("member")
                        + " (member_id, tier, version) VALUES (?, ?, 1)")) {
            insert.setString(1, member);
            insert.setString(2, tier);
            insert.executeUpdate();
        } catch (final SQLException refusal) {
            this.sqlState = refusal.getSQLState();
        }
    }

    @Then("the database refuses it with the SQLSTATE {string}")
    public void refusedWithTheSqlState(final String sqlState) {
        assertThat(this.sqlState).isEqualTo(sqlState);
    }

    // [at -> scn~persistence.aggregate-repository-refuses-an-asynchronous-change-of-an-append-only-aggregate-when-the-gateway-applies-it~1]
    // [itest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    @When("the application's login sets the amount of {string} to {int} asynchronously under the key {string}")
    public void setsTheAmountAsynchronously(final String receipt, final int amount, final String key)
            throws SQLException {
        try (java.sql.Connection connection = this.session.dataSource().getConnection()) {
            connection.setAutoCommit(false);
            try (java.sql.PreparedStatement update = connection.prepareStatement(WriteMarker.asynchronous(Optional
                    .of(key), Optional.of(Duration.ofSeconds(30))) + "UPDATE " + table("receipt")
                    + " SET amount = CAST(? AS numeric) WHERE receipt_id = ?")) {
                // The gateway takes the parameters of an asynchronous write as text only (E-PG-10).
                update.setString(1, String.valueOf(amount));
                update.setString(2, receipt);
                update.executeUpdate();
            }
            connection.commit();
        }
    }

    @Then("the outcome of the key {string} is refused with {string}")
    public void refusedKey(final String key, final String code) {
        final SaveOutcome refusal = this.repositories.awaitOutcome(key, APPLIED);
        assertThat(refusal.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(refusal.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(refusal.refusal().orElseThrow().getMessage()).contains(key, "append-only");
    }

    @Then("the receipt {string} is stored with the amount {int}")
    public void receiptStored(final String receipt, final int amount) {
        assertThat(jdbc().queryForObject("SELECT amount FROM " + table("receipt") + " WHERE receipt_id = ?",
                BigDecimal.class, receipt)).isEqualByComparingTo(BigDecimal.valueOf(amount));
    }

    private SemanticGraphRepository<Receipt, String> receipts() {
        return this.repositories.repository(Receipt.class);
    }

    // [at -> scn~persistence.idempotent-asynchronous-writer-writes-a-new-version-with-a-new-key~1]
    @When("the application changes the amount of {string} to {int} and saves it")
    public void change(final String payment, final int amount) {
        final Payment found = payments().findById(payment).orElseThrow();
        found.amount = BigDecimal.valueOf(amount);
        this.session.clear();
        payments().save(found);
    }

    @Then("the gateway answers that the transaction with the key {string} was in its write log already")
    public void answeredAsResend(final String key) {
        assertThat(this.session.statements().getFirst()).startsWith(marker(key) + "INSERT");
        assertThat(this.session.warnings()).anySatisfy(warning -> assertThat(warning).contains("W-SGC-96",
                "in the write log", "already"));
    }

    /** The marker of a transaction's first write: its key and the repositories' deadline. */
    private String marker(final String key) {
        return WriteMarker.asynchronous(Optional.of(key), Optional.of(this.repositories.deadline()));
    }

    @Then("the gateway takes the transaction with the key {string} as a new one")
    public void answeredAsNew(final String key) {
        assertThat(this.session.statements().getFirst()).startsWith(marker(key) + "UPDATE");
        assertThat(this.session.warnings()).isNotEmpty().allSatisfy(warning -> assertThat(warning)
                .contains("W-SGC-96").doesNotContain("already"));
    }

    @Then("the payment {string} is stored once, with the amount {int} at version {int}")
    public void storedOnce(final String payment, final int amount, final int version) {
        hasAmount(payment, amount, version);
        assertThat(jdbc().queryForObject("SELECT count(*) FROM " + table("payment") + " WHERE payment_id = ?",
                Integer.class, payment)).isOne();
    }

    @Then("the payment {string} has the amount {int} at version {int}")
    public void hasAmount(final String payment, final int amount, final int version) {
        // The gateway applies an asynchronous write later, and a read in the session that wrote it waits for the apply
        // (G7, proven at the gateway 7d81688).
        final Payment found = payments().findById(payment).orElseThrow();
        assertThat(found.amount).isEqualByComparingTo(BigDecimal.valueOf(amount));
        assertThat(found.version).isEqualTo(version);
    }

    // [at -> scn~persistence.aggregate-repository-saves-and-finds-an-aggregate~1]
    @When("the application saves the customer {string} named {string} who knows {string} and {string}")
    public void savesWhoKnows(final String customer, final String name, final String first, final String second) {
        customers().save(knowing(customer, name, first, second));
    }

    @Then("finding {string} in the same session gives {string} who knows {string} and {string}, at version {int}")
    public void finds(final String customer, final String name, final String first, final String second,
            final int version) {
        final Customer found = customers().findById(customer).orElseThrow();
        assertThat(found.fullName).isEqualTo(name);
        assertThat(found.knows).extracting(known -> known.customerId).containsExactly(first, second);
        assertThat(found.version).isEqualTo(version);
    }

    @Given("the application saved the customer {string} named {string}, and another instance renamed it {string}")
    public void renamedByAnother(final String customer, final String name, final String rename) {
        this.copy = customers().save(new Customer(customer, name));
        final Customer other = customers().findById(customer).orElseThrow();
        other.fullName = rename;
        customers().save(other);
    }

    // [at -> scn~persistence.aggregate-repository-refuses-saving-an-aggregate-another-instance-changed~1]
    @When("the application saves its copy of {string} named {string}")
    public void savesItsCopy(final String customer, final String name) {
        assertThat(this.copy.customerId).isEqualTo(customer);
        this.copy.fullName = name;
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> customers().save(this.copy));
    }

    @Then("the save fails with {string} naming {string} and {string}")
    public void saveFails(final String code, final String aggregate, final String identity) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(aggregate + " " + identity);
    }

    @Then("{string} is still named {string}, at version {int}")
    public void stillNamed(final String customer, final String name, final int version) {
        final Customer found = customers().findById(customer).orElseThrow();
        assertThat(found.fullName).isEqualTo(name);
        assertThat(found.version).isEqualTo(version);
    }

    @Given("the application saved the customer {string} named {string} who knows {string}")
    public void savedWhoKnows(final String customer, final String name, final String known) {
        customers().save(knowing(customer, name, known));
    }

    // [at -> scn~persistence.aggregate-repository-deletes-an-aggregate~1]
    @When("the application deletes {string}")
    public void deletes(final String customer) {
        customers().delete(customers().findById(customer).orElseThrow());
    }

    @Then("{string} is not found, and no relationship of {string} is left")
    public void notFound(final String customer, final String same) {
        assertThat(customers().findById(customer)).isEmpty();
        assertThat(jdbc().queryForObject("SELECT count(*) FROM " + table("customer_knows") + " WHERE source_id = ?",
                Integer.class, same)).isZero();
    }

    // [at -> scn~persistence.aggregate-repository-refuses-mixing-write-modes-in-one-transaction~1]
    @When("the application saves the payment {string} and then the customer {string} in one transaction")
    public void savesBoth(final String payment, final String customer) {
        final TransactionTemplate transaction = new TransactionTemplate(new SemanticGraphTransactionManager(
                this.session.dataSource()));
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> transaction.executeWithoutResult(
                status -> {
                    payments().save(new Payment(payment, 10));
                    customers().save(new Customer(customer, "Ada"));
                }));
    }

    @Then("the save of {string} fails with {string} naming {string} and {string}")
    public void mixedFails(final String customer, final String code, final String first, final String second) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains("the " + first + ", which has asynchronous",
                "the " + second + ", which has synchronous");
        assertThat(this.session.statements()).noneMatch(statement -> statement.contains("customer"));
    }

    @Then("neither {string} nor {string} is stored")
    public void neitherStored(final String payment, final String customer) {
        assertThat(payments().findById(payment)).isEmpty();
        assertThat(customers().findById(customer)).isEmpty();
    }

    private void add(final Concept concept) {
        this.concepts.put(concept.name(), concept);
        this.model = new SemanticModel("urn:x#", "x", new ArrayList<>(this.concepts.values()), List.of());
        final SemanticModel model = this.model;
        new SemanticGraphTemplate(new JdbcTemplate(this.session.dataSource()), new SemanticGraphTranslator(model,
                new PostgresqlDatabase(), Optional.of(this.schema.schema()), this.schema.graph()))
                .createRelationalSchema();
        this.repositories = new SemanticGraphRepositories(this.session.dataSource(), model, new PostgresqlDatabase(),
                Optional.of(this.schema.schema()), Customer.class, Payment.class, Wallet.class, Receipt.class)
                .guardVersions();
    }

    private SemanticGraphRepository<Payment, String> payments() {
        return this.repositories.repository(Payment.class);
    }

    private SemanticGraphRepository<Customer, String> customers() {
        return this.repositories.repository(Customer.class);
    }

    private static Customer knowing(final String customer, final String name, final String... known) {
        final Customer saved = new Customer(customer, name);
        for (final String other : known) {
            saved.knows.add(new Customer(other, ""));
        }
        return saved;
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(this.session.dataSource());
    }

    private String table(final String name) {
        return this.schema.schema() + "." + name;
    }
}

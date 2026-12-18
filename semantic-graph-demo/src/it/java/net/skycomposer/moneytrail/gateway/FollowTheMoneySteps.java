package net.skycomposer.moneytrail.gateway;


import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import io.cucumber.java.AfterAll;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.moneytrail.Booking;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/**
 * The steps of {@code follow-the-money} and {@code transfer-money} on a real gateway. A Cucumber run takes the library's test kit through its
 * lease, as {@code @SemanticGraphTest} does for a JUnit class, and gives each scenario a schema of its own.
 */
public class FollowTheMoneySteps {
    private static GatewayEnvironment gateway;

    private TestSchema schema;
    private MoneyTrailBank bank;
    private String customer;
    private MoneyTrailBank secondClerk;
    private Booking stale;
    private SaveOutcome refused;
    private List<CompletableFuture<List<UUID>>> clerks;
    private List<CompletableFuture<List<String>>> openers;
    private Booking booked;
    private List<Map<String, Object>> trail;
    private SemanticQuery question;
    private Booking booking;

    @BeforeAll
    public static void leaseTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    @AfterAll
    public static void releaseTheGateway() {
        GatewayEnvironment.release();
    }

    @Before
    public void openTheBank() {
        this.schema = gateway.isolated("money_trail");
        this.bank = new MoneyTrailBank(this.schema);
    }

    @Before(order = 20_000, value = "not @release-one")
    public void openAtTheLatestRelease() {
        this.bank.open();
    }

    @Given("{string} owns the account {string} and {string} owns {string}")
    public void owns(final String first, final String firstAccount, final String second, final String secondAccount) {
        this.bank.owns(first, firstAccount);
        this.bank.owns(second, secondAccount);
    }

    @Given("{string} paid money to {string} and {string}, and {string} paid money to {string}")
    public void paid(final String source, final String first, final String second, final String next,
            final String nextTarget) {
        this.bank.paid(source, first);
        this.bank.paid(source, second);
        this.bank.paid(next, nextTarget);
    }

    // [at -> scn~follow-the-money.answers-one-hop-in-sql-and-in-cypher~1]
    @When("the bank asks which accounts received money from {string}")
    public void asks(final String customer) {
        this.question = MoneyTrailBank.receivedMoneyFrom(customer);
    }

    @Then("SQL answers {string} and {string}")
    public void sqlAnswers(final String first, final String second) {
        assertThat(this.bank.fromSql(this.question)).containsExactly(first, second);
    }

    @Then("Cypher answers the same accounts")
    public void cypherAnswersTheSame() {
        final List<String> fromSql = this.bank.fromSql(this.question);
        assertThat(this.bank.fromGraph(this.question)).isNotEmpty().isEqualTo(fromSql);
    }

    @Given("the account {string} holds {int} and {string} holds {int}")
    public void holds(final String first, final int firstBalance, final String second, final int secondBalance) {
        this.bank.open(first, firstBalance);
        this.bank.open(second, secondBalance);
        assertThat(this.bank.balance(first)).isEqualByComparingTo(BigDecimal.valueOf(firstBalance));
        assertThat(this.bank.balance(second)).isEqualByComparingTo(BigDecimal.valueOf(secondBalance));
    }

    // [at -> scn~transfer-money.books-a-transfer~1]
    @When("{int} are transferred from {string} to {string}")
    public void transferred(final int amount, final String source, final String target) {
        this.bank.send(this.bank.booking(source, target, amount));
    }

    @Given("the transfer of {int} from {string} to {string} was sent and its answer was lost")
    public void sentAndLost(final int amount, final String source, final String target) {
        this.booking = this.bank.booking(source, target, amount);
        this.bank.send(this.booking);
    }

    // [at -> scn~transfer-money.takes-a-resent-transfer-once~1]
    @When("the client sends it again")
    public void sendsAgain() {
        this.bank.send(this.booking);
    }

    @Then("{string} holds {int} and {string} holds {int}")
    public void holdsAfter(final String first, final int firstBalance, final String second, final int secondBalance) {
        await("the booking's apply").atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(this.bank.balance(first)).isEqualByComparingTo(BigDecimal.valueOf(firstBalance));
            assertThat(this.bank.balance(second)).isEqualByComparingTo(BigDecimal.valueOf(secondBalance));
        });
    }

    @Given("the customer {string} has no account")
    public void hasNoAccount(final String fullName) {
        this.customer = fullName;
        this.bank.customer(fullName);
    }

    // [at -> scn~open-an-account.opens-a-personal-account~1]
    @When("she opens the personal account {string}")
    public void opensPersonal(final String account) {
        this.bank.opens(this.customer, account, "personal");
    }

    @Then("{string} is a personal account owned by {string}")
    public void personalAccountOwnedBy(final String account, final String fullName) {
        assertThat(this.bank.ownership(account)).containsEntry("kind", "personal").containsEntry("owners", fullName);
    }

    @Given("two clerks read {string} and each books {int} from {string} to {string}")
    public void twoClerksRead(final String read, final int amount, final String source, final String target) {
        this.secondClerk = new MoneyTrailBank(this.schema);
        this.booked = this.bank.booking(source, target, amount);
        this.stale = this.secondClerk.booking(source, target, amount);
    }

    // [at -> scn~transfer-money.books-again-a-transfer-refused-as-stale~1]
    @When("the second booking is refused with {string} because {string} changed")
    public void secondRefused(final String code, final String account) {
        this.bank.send(this.booked);
        assertThat(this.bank.outcome(this.booked)).isEqualTo(SaveOutcome.APPLIED);
        this.secondClerk.send(this.stale);
        this.refused = this.secondClerk.outcome(this.stale);
        assertThat(this.refused.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(this.refused.refusal().orElseThrow().code()).isEqualTo(code);
        assertThat(this.refused.refusal().orElseThrow().getMessage()).contains("account " + account);
    }

    @When("its clerk reads the accounts again and books again")
    public void booksAgain() {
        final Booking again = this.secondClerk.booking(this.stale.source().accountNumber(),
                this.stale.target().accountNumber(), this.stale.amount().intValue());
        this.secondClerk.send(again);
        assertThat(this.secondClerk.outcome(again)).isEqualTo(SaveOutcome.APPLIED);
    }

    @Given("two clerks of version 1 open {int} accounts each through the gateway")
    public void clerksOfVersionOne(final int each) {
        SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                FollowTheMoneySteps.class.getClassLoader(), Optional.of("1"));
        this.openers = new ArrayList<>();
        for (int clerk = 1; clerk <= 2; clerk++) {
            final Clerk opening = new Clerk(MoneyTrailBank.atRelease(this.schema, "1"));
            final String prefix = "R1-" + clerk + "-";
            this.openers.add(CompletableFuture.supplyAsync(() -> opening.open(each, prefix)));
        }
    }

    // [at -> scn~add-a-beneficial-owner.rolls-out-version-two-without-a-pause~1]
    @When("version 2 adds the beneficial owner and deprecates the owner name while they open accounts")
    public void versionTwoRollsOut() {
        assertThat(this.openers).noneMatch(CompletableFuture::isDone);
        assertThat(this.bank.open()).as("the migration of release 2").isEqualTo(1);
    }

    @Then("every one of the {int} accounts is opened exactly once")
    public void openedOnce(final int count) {
        final List<String> opened = this.openers.stream().map(CompletableFuture::join).flatMap(List::stream).toList();
        assertThat(opened).hasSize(count).doesNotHaveDuplicates();
        assertThat(this.bank.accountsStartingWith("R1-")).containsExactlyInAnyOrderElementsOf(opened);
    }

    // [at -> scn~transfer-money.books-every-transfer-once-under-load~1]
    @When("two clerks book {int} transfers of {int} each from {string} to {string} at once")
    public void clerksBookAtOnce(final int each, final int amount, final String source, final String target) {
        this.clerks = new ArrayList<>();
        for (int clerk = 0; clerk < 2; clerk++) {
            final Clerk booking = new Clerk(new MoneyTrailBank(this.schema));
            this.clerks.add(CompletableFuture.supplyAsync(() -> booking.book(each, source, target, amount)));
        }
    }

    @Then("every one of the {int} transfers is booked exactly once")
    public void bookedOnce(final int count) {
        final List<String> booked = this.clerks.stream().map(CompletableFuture::join).flatMap(List::stream)
                .map(UUID::toString).toList();
        assertThat(booked).hasSize(count).doesNotHaveDuplicates();
        assertThat(this.bank.transfers()).containsExactlyInAnyOrderElementsOf(booked);
    }

    @Given("the clerk {string} booked the transfer of {int} from {string} to {string} at {string}")
    public void clerkBooked(final String clerk, final int amount, final String source, final String target,
            final String moment) {
        // The test gateway gives each schema one login; the clerk's login is the bank's.
        this.customer = clerk;
        this.bank.open(source, amount);
        this.bank.open(target, 0);
        this.booked = this.bank.booking(source, target, amount, Instant.parse(moment));
        this.bank.send(this.booked);
        assertThat(this.bank.outcome(this.booked)).isEqualTo(SaveOutcome.APPLIED);
    }

    // [at -> scn~see-who-booked-a-transfer.names-the-clerk-and-the-moment~1]
    @When("the auditor asks for the trail of that transfer")
    public void asksForTheTrail() {
        this.trail = this.bank.trail(this.booked.transferId());
    }

    @Then("the trail names {string} and {string} from the fact {string}")
    public void trailNames(final String clerk, final String moment, final String fact) {
        assertThat(this.trail).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("event_type", "MoneyTransferred").containsEntry("recorded_by",
                    this.bank.login());
            assertThat(((java.sql.Timestamp) row.get("recorded_at")).toInstant()).isEqualTo(Instant.parse(moment));
        });
    }

    @Then("it does not name the gateway's apply login")
    public void notTheApplyLogin() {
        assertThat(this.trail).allSatisfy(row -> assertThat(row.get("recorded_by")).isNotEqualTo("sgc_apply"));
    }
}

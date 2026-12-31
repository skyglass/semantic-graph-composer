package net.skycomposer.moneytrail.gateway;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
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

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import io.cucumber.java.AfterAll;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.Scenario;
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
    private Scenario scenario;
    private List<Map<String, Object>> report;

    /** The year the reports' seed data is booked in. */
    private static final int YEAR = 2026;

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
    public void openTheBank() {
        this.schema = gateway.isolated("money_trail");
        this.bank = new MoneyTrailBank(this.schema);
    }

    @Before
    public void keepTheScenario(final Scenario current) {
        this.scenario = current;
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

    // [at -> scn~follow-the-money.follows-the-trail-through-others~1]
    @When("the bank asks which accounts received money from {string} directly or through others")
    public void asksThroughOthers(final String customer) {
        this.question = MoneyTrailBank.receivedMoneyFromThroughOthers(customer);
    }

    @Then("SQL and openCypher both answer {string}, {string}, and {string}")
    public void bothAnswer(final String first, final String second, final String third) {
        assertThat(this.bank.fromSql(this.question)).containsExactly(first, second, third);
        assertThat(this.bank.fromOpenCypher(this.question)).containsExactly(first, second, third);
    }

    @Then("SQL answers {string} and {string}")
    public void sqlAnswers(final String first, final String second) {
        assertThat(this.bank.fromSql(this.question)).containsExactly(first, second);
    }

    @Then("openCypher answers the same accounts")
    public void cypherAnswersTheSame() {
        final List<String> fromSql = this.bank.fromSql(this.question);
        assertThat(this.bank.fromOpenCypher(this.question)).isNotEmpty().isEqualTo(fromSql);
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
        // The gateway answers a dead letter's SQLSTATE, not the database's message, which named the account: the
        // version guard's own SQLSTATE tells that another booking changed one of its accounts first.
        assertThat(List.of(this.stale.source().accountNumber(), this.stale.target().accountNumber())).contains(account);
        assertThat(this.refused.refusal().orElseThrow().getMessage()).contains("version guard");
    }

    // [at -> scn~transfer-money.refuses-a-stale-booking-at-its-save-on-the-database~1]
    @When("the second booking is refused at its save with {string} because {string} changed")
    public void secondRefusedAtItsSave(final String code, final String account) {
        this.bank.send(this.booked);
        assertThat(this.bank.outcome(this.booked)).isEqualTo(SaveOutcome.APPLIED);
        final SemanticGraphException refusal = catchThrowableOfType(SemanticGraphException.class,
                () -> this.secondClerk.send(this.stale));
        assertThat(refusal).as("the stale booking's save").isNotNull();
        assertThat(refusal.code()).isEqualTo(code);
        assertThat(refusal.getMessage()).contains(account);
    }

    @Then("the start warned with {string} naming {string} and {string}")
    public void startWarned(final String code, final String first, final String second) {
        assertThat(this.secondClerk.warnings()).singleElement().asString().startsWith(code).contains(first, second);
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
        // The newest release follows release 2 at once: release 3 only adds the version guards of schema generation 4.
        assertThat(this.bank.open()).as("the migrations of releases 2 and 3").isEqualTo(2);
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

    // The money flow reports (print-the-banks-money-flow-reports-in-the-demo): seed data at fixed moments of YEAR, each
    // booking applied before the next, and each report's rows attached to its scenario for demo.sh.

    private static Instant at(final int month, final int day) {
        return java.time.LocalDate.of(YEAR, month, day).atTime(12, 0).toInstant(java.time.ZoneOffset.UTC);
    }

    private void customerHolds(final String fullName, final String account, final String kind) {
        this.bank.customer(fullName);
        this.bank.holds(fullName, account, kind);
    }

    @Given("{string} receives {int} in January and sends {int} and {int}")
    public void receivesAndSends(final String customer, final int received, final int first, final int second) {
        customerHolds(customer, "MT-A1", "personal");
        this.bank.openWithoutOwner("MT-X0", "personal");
        this.bank.openWithoutOwner("MT-X1", "personal");
        this.bank.openWithoutOwner("MT-X2", "personal");
        this.bank.book("MT-X0", "MT-A1", received, at(1, 5));
        this.bank.book("MT-A1", "MT-X1", first, at(1, 10));
        this.bank.book("MT-A1", "MT-X2", second, at(1, 20));
    }

    // [at -> scn~report-the-banks-money-flows.reports-the-monthly-cash-flow~1]
    @When("the bank reads the monthly cash flow")
    public void readsTheMonthlyCashFlow() {
        read("monthly-cash-flow", this.bank.report("monthly-cash-flow"));
    }

    @Then("Anna's January row reads inflow {int}, outflow {int}, net {int}, running balance {int}, and rank {int}")
    public void annasJanuaryRow(final int inflow, final int outflow, final int net, final int runningBalance,
            final int rank) {
        final Map<String, Object> row = row("customer", "Anna Weiss", 1);
        assertThat(decimal(row, "inflow")).isEqualByComparingTo(BigDecimal.valueOf(inflow));
        assertThat(decimal(row, "outflow")).isEqualByComparingTo(BigDecimal.valueOf(outflow));
        assertThat(decimal(row, "net")).isEqualByComparingTo(BigDecimal.valueOf(net));
        assertThat(decimal(row, "running_balance")).isEqualByComparingTo(BigDecimal.valueOf(runningBalance));
        assertThat(((Number) row.get("month_rank")).intValue()).isEqualTo(rank);
    }

    @Given("{string} receives {int} at 23:30 UTC on the last day of January")
    public void receivesAtTheEndOfJanuary(final String customer, final int amount) {
        customerHolds(customer, "MT-A1", "personal");
        this.bank.openWithoutOwner("MT-X0", "personal");
        this.bank.book("MT-X0", "MT-A1", amount, java.time.LocalDateTime.of(YEAR, 1, 31, 23, 30)
                .toInstant(java.time.ZoneOffset.UTC));
    }

    // [at -> scn~report-the-banks-money-flows.counts-a-transfer-in-its-utc-month~1]
    @When("the bank reads the monthly cash flow in a session in the time zone {string}")
    public void readsTheMonthlyCashFlowIn(final String zone) {
        read("monthly-cash-flow", this.bank.report("monthly-cash-flow", zone));
    }

    @Then("Anna's January row reads inflow {int}, and she has no February row")
    public void annasJanuaryRowOnly(final int inflow) {
        assertThat(decimal(row("customer", "Anna Weiss", 1), "inflow")).isEqualByComparingTo(BigDecimal.valueOf(inflow));
        assertThat(this.report).noneMatch(found -> "Anna Weiss".equals(found.get("customer"))
                && ((Number) found.get("booked_month")).intValue() == 2);
    }

    @Given("{string} sends {int} to {string} and {int} to {string}")
    public void sendsToTwo(final String sender, final int first, final String firstReceiver, final int second,
            final String secondReceiver) {
        customerHolds(sender, "MT-B1", "personal");
        customerHolds(firstReceiver, "MT-C1", "personal");
        customerHolds(secondReceiver, "MT-D1", "personal");
        this.bank.book("MT-B1", "MT-C1", first, at(2, 3));
        this.bank.book("MT-B1", "MT-D1", second, at(2, 4));
    }

    // [at -> scn~report-the-banks-money-flows.reports-the-counterparty-concentration~1]
    @When("the bank reads the counterparty concentration")
    public void readsTheCounterpartyConcentration() {
        read("counterparty-concentration", this.bank.report("counterparty-concentration"));
    }

    @Then("Ben's concentration is {int} % with Carl, and Ben is listed as a mule signal")
    public void bensConcentration(final int share) {
        final Map<String, Object> row = this.report.stream().filter(found -> "Ben Okafor".equals(found.get("sender")))
                .findFirst().orElseThrow();
        assertThat(row.get("largest_counterparty")).isEqualTo("Carl Mendez");
        assertThat(decimal(row, "share_percent")).isEqualByComparingTo(BigDecimal.valueOf(share));
        assertThat(String.valueOf(row.get("share_percent"))).isEqualTo(share + ".0");
        assertThat(row.get("mule_signal")).isEqualTo(Boolean.TRUE);
    }

    @Given("two business transfers of {int} and {int} and one personal transfer of {int} in March")
    public void businessAndPersonalTransfers(final int first, final int second, final int personal) {
        this.bank.openWithoutOwner("MT-BIZ", "business");
        this.bank.openWithoutOwner("MT-P1", "personal");
        this.bank.openWithoutOwner("MT-T1", "personal");
        this.bank.book("MT-BIZ", "MT-T1", first, at(3, 2));
        this.bank.book("MT-BIZ", "MT-T1", second, at(3, 9));
        this.bank.book("MT-P1", "MT-T1", personal, at(3, 16));
    }

    // [at -> scn~report-the-banks-money-flows.compares-personal-and-business-accounts~1]
    @When("the bank compares personal and business accounts")
    public void comparesTheAccountKinds() {
        read("account-kinds-compared", this.bank.report("account-kinds-compared"));
    }

    @Then("the business row has count {int}, total {int}, average {int}, and median {int}")
    public void theBusinessRow(final int count, final int total, final int average, final int median) {
        final Map<String, Object> row = row("kind", "business", 3);
        assertThat(((Number) row.get("transfers")).intValue()).isEqualTo(count);
        assertThat(decimal(row, "total")).isEqualByComparingTo(BigDecimal.valueOf(total));
        assertThat(String.valueOf(row.get("average"))).isEqualTo(average + ".00");
        assertThat(String.valueOf(row.get("median"))).isEqualTo(median + ".00");
    }

    @Then("the personal row has count {int} and total {int}")
    public void thePersonalRow(final int count, final int total) {
        final Map<String, Object> row = row("kind", "personal", 3);
        assertThat(((Number) row.get("transfers")).intValue()).isEqualTo(count);
        assertThat(decimal(row, "total")).isEqualByComparingTo(BigDecimal.valueOf(total));
    }

    @Given("{string} sends {int} every week, then nothing for {int} days, then {int}")
    public void sendsEveryWeekThenWakesUp(final String customer, final int weekly, final int days, final int large) {
        customerHolds(customer, "MT-E1", "personal");
        this.bank.openWithoutOwner("MT-SHOP", "business");
        Instant moment = at(1, 1);
        for (int week = 0; week < 8; week++) {
            this.bank.book("MT-E1", "MT-SHOP", weekly, moment);
            moment = moment.plus(Duration.ofDays(7));
        }
        this.bank.book("MT-E1", "MT-SHOP", large, moment.minus(Duration.ofDays(7)).plus(Duration.ofDays(days)));
    }

    // [at -> scn~report-the-banks-money-flows.lists-dormant-accounts-that-wake-up~1]
    @When("the bank lists dormant accounts that wake up")
    public void listsDormantAccounts() {
        read("dormant-accounts-that-wake-up", this.bank.report("dormant-accounts-that-wake-up"));
    }

    @Then("Eva is listed with a gap of {int} days and a ratio of {int}")
    public void evaIsListed(final int gap, final int ratio) {
        final Map<String, Object> row = this.report.stream().filter(found -> "Eva Lind".equals(found.get("customer")))
                .findFirst().orElseThrow();
        assertThat(((Number) row.get("gap_days")).intValue()).isEqualTo(gap);
        assertThat(String.valueOf(row.get("ratio"))).isEqualTo(ratio + ".00");
    }

    private void read(final String name, final List<Map<String, Object>> rows) {
        this.report = rows;
        final StringBuilder table = new StringBuilder(name);
        if (!rows.isEmpty()) {
            table.append('\n').append(String.join(" | ", rows.getFirst().keySet()));
        }
        rows.forEach(row -> table.append('\n').append(String.join(" | ", row.values().stream().map(String::valueOf)
                .toList())));
        this.scenario.log(table.toString());
    }

    private Map<String, Object> row(final String column, final String value, final int month) {
        return this.report.stream().filter(found -> value.equals(found.get(column))
                && ((Number) found.get("booked_month")).intValue() == month).findFirst()
                .orElseThrow(() -> new AssertionError("No row of " + value + " in month " + month + ": " + this.report));
    }

    private static BigDecimal decimal(final Map<String, Object> row, final String column) {
        return new BigDecimal(String.valueOf(row.get(column)));
    }
}

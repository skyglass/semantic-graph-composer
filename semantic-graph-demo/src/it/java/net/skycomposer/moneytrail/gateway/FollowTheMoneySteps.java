package net.skycomposer.moneytrail.gateway;


import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import io.cucumber.java.AfterAll;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.moneytrail.Booking;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/**
 * The steps of {@code follow-the-money} and {@code transfer-money} on a real gateway. A Cucumber run takes the library's test kit through its
 * lease, as {@code @SemanticGraphTest} does for a JUnit class, and gives each scenario a schema of its own.
 */
public class FollowTheMoneySteps {
    private static GatewayEnvironment gateway;

    private MoneyTrailBank bank;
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
        this.bank = new MoneyTrailBank(gateway.isolated("money_trail"));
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
}

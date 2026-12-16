package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import io.cucumber.java.AfterAll;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;

/**
 * The steps of {@code follow-the-money} on a real gateway. A Cucumber run takes the library's test kit through its
 * lease, as {@code @SemanticGraphTest} does for a JUnit class, and gives each scenario a schema of its own.
 */
public class FollowTheMoneySteps {
    private static GatewayEnvironment gateway;

    private MoneyTrailBank bank;
    private SemanticQuery question;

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
}

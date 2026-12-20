package net.skycomposer.semanticgraph.gateway.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Event;

import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.After;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.gateway.client.ClientApplicationFixture.Outcome;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/** The glue of {@code test-gateway-provider}: runs test classes of a client application with JUnit's test kit. */
public class GatewayProviderSteps {
    private final List<Class<? extends ClientApplicationFixture>> testClasses = new ArrayList<>();
    private final Map<Class<?>, EngineExecutionResults> results = new LinkedHashMap<>();
    private String gatewayJar = System.getProperty(SemanticGraphExtension.GATEWAY_JAR);

    /** Holds the gateway for every scenario, so the test runs of the scenarios share it, as a build's test classes do. */
    @BeforeAll
    public static void leaseTheGateway() {
        GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(SemanticGraphExtension.GATEWAY_JAR)));
    }

    /** Names the log of the gateway a failed scenario used, so its cause is one file away. */
    @After(order = Integer.MAX_VALUE)
    public void nameTheGatewayLog(final Scenario scenario) {
        if (scenario.isFailed()) {
            scenario.log("The log of the gateway this scenario used: " + GatewayEnvironment.gatewayLog());
        }
    }

    @AfterAll
    public static void endTheLease() {
        GatewayEnvironment.release();
    }

    @Given("a test class annotated with @SemanticGraphTest")
    public void aTestClass() {
        this.testClasses.add(FirstClientFixture.class);
    }

    @Given("two test classes annotated with @SemanticGraphTest")
    public void twoTestClasses() {
        this.testClasses.add(FirstClientFixture.class);
        this.testClasses.add(SecondClientFixture.class);
    }

    @Given("the customer {string} is not stored in its schema")
    public void theCustomerIsNotStored(final String customerId) {
        // Checked by the test class itself before it saves, in the schema it gets: see the Then steps.
        ClientApplicationFixture.customerId = customerId;
    }

    @Given("no gateway jar is named")
    public void noGatewayJar() {
        this.gatewayJar = " ";
    }

    // [at -> scn~persistence.test-gateway-provider-writes-and-reads-an-aggregate-through-the-gateway~1]
    @When("the test saves the customer {string} named {string} and reads it back")
    public void theTestSavesAndReads(final String customerId, final String fullName) {
        ClientApplicationFixture.customerId = customerId;
        ClientApplicationFixture.fullName = fullName;
        run();
    }

    // [at -> scn~persistence.test-gateway-provider-gives-each-test-class-its-own-schema~1]
    @When("each test class saves the customer {string}")
    public void eachTestClassSaves(final String customerId) {
        ClientApplicationFixture.customerId = customerId;
        run();
    }

    // [at -> scn~persistence.test-gateway-provider-refuses-a-test-without-a-gateway~1]
    @When("the test starts")
    public void theTestStarts() {
        run();
    }

    @Then("it reads the customer {string} named {string} through the gateway")
    public void itReadsTheCustomer(final String customerId, final String fullName) {
        assertSucceeded();
        final Outcome outcome = ClientApplicationFixture.OUTCOMES.get(FirstClientFixture.class);
        assertThat(outcome.before()).as("customers %s before the save", customerId).isZero();
        assertThat(outcome.read()).hasSize(1);
        assertThat(outcome.read().getFirst().values()).map(String::valueOf).contains(customerId, fullName);
    }

    @Then("each test class finds one customer {string}, in a schema of its own")
    public void eachFindsItsOwn(final String customerId) {
        assertSucceeded();
        final Outcome first = ClientApplicationFixture.OUTCOMES.get(FirstClientFixture.class);
        final Outcome second = ClientApplicationFixture.OUTCOMES.get(SecondClientFixture.class);
        assertThat(List.of(first.before(), second.before())).containsOnly(0);
        assertThat(first.read()).hasSize(1);
        assertThat(second.read()).hasSize(1);
        assertThat(first.schema()).isNotEqualTo(second.schema()).startsWith("first_");
        assertThat(second.schema()).startsWith("second_");
    }

    @Then("it is refused with {word}")
    public void itIsRefusedWith(final String code) {
        assertThat(ClientApplicationFixture.OUTCOMES).as("tests that ran").isEmpty();
        assertThat(refusal()).startsWith(code + ":");
    }

    @Then("the mitigation says to build the pinned gateway with {word}")
    public void theMitigationSays(final String script) {
        assertThat(refusal()).contains("Mitigation:").contains(script);
    }

    private void run() {
        ClientApplicationFixture.OUTCOMES.clear();
        for (final Class<? extends ClientApplicationFixture> testClass : this.testClasses) {
            this.results.put(testClass, EngineTestKit.engine("junit-jupiter").selectors(selectClass(testClass))
                    .configurationParameter(SemanticGraphExtension.GATEWAY_JAR, this.gatewayJar).execute());
        }
    }

    private void assertSucceeded() {
        this.results.forEach((testClass, result) -> assertThat(result.testEvents().failed().count())
                .as("failed tests of %s: %s", testClass.getSimpleName(), failures(result)).isZero());
        this.results.forEach((testClass, result) -> assertThat(result.testEvents().succeeded().count())
                .as("tests of %s: %s", testClass.getSimpleName(), failures(result)).isEqualTo(1));
    }

    private String refusal() {
        final EngineExecutionResults result = this.results.get(FirstClientFixture.class);
        return result.containerEvents().failed().stream().map(GatewayProviderSteps::message).findFirst()
                .orElseThrow(() -> new AssertionError("The test class was not refused."));
    }

    private static String failures(final EngineExecutionResults result) {
        return result.allEvents().failed().stream().map(GatewayProviderSteps::message)
                .collect(Collectors.joining("; "));
    }

    private static String message(final Event event) {
        return event.getPayload(org.junit.platform.engine.TestExecutionResult.class)
                .flatMap(org.junit.platform.engine.TestExecutionResult::getThrowable).map(Throwable::getMessage)
                .orElse("");
    }
}

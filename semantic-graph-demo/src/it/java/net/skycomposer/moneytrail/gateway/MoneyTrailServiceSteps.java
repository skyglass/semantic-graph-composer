package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.moneytrail.service.MoneyTrailService;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The steps of {@code serve-money-trail-over-http}: Money Trail's service, started in this JVM on a schema of its own
 * through a real gateway, called over HTTP as a clerk's browser or script would.
 */
public class MoneyTrailServiceSteps {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static GatewayEnvironment gateway;

    private TestSchema schema;
    private final List<ConfigurableApplicationContext> instances = new ArrayList<>();
    private String service;
    private String releaseTwo;
    private HttpResponse<String> answer;
    private final List<Integer> answers = new ArrayList<>();
    private UUID transfer;
    private final AtomicBoolean writing = new AtomicBoolean();
    private CompletableFuture<List<String>> opened;

    @BeforeAll
    public static void leaseTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    @AfterAll
    public static void releaseTheGateway() {
        GatewayEnvironment.release();
    }

    @Before("@service")
    public void aSchemaOfItsOwn() {
        this.schema = gateway.isolated("money_trail_service");
    }

    @After("@service")
    public void stopTheInstances() {
        this.writing.set(false);
        if (this.opened != null) {
            this.opened.join();
        }
        this.instances.forEach(ConfigurableApplicationContext::close);
    }

    @Given("Money Trail's service of release {string} runs")
    public void runs(final String release) {
        this.service = start(release);
    }

    // [at -> scn~serve-money-trail-over-http.opens-an-account~1]
    @When("the clerk opens the account {string} with {int} through the service")
    public void opens(final String account, final int balance) throws IOException, InterruptedException {
        this.answer = open(this.service, account, balance);
    }

    @Then("the service answers {int} and the account {string} holds {int}")
    public void answersAndHolds(final int status, final String account, final int balance)
            throws IOException, InterruptedException {
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(status);
        assertThat(get(this.service + "/accounts/" + account).get("balance").decimalValue())
                .isEqualByComparingTo(String.valueOf(balance));
    }

    @Given("the clerk opened the accounts {string} with {int} and {string} with {int} through the service")
    public void opened(final String first, final int firstBalance, final String second, final int secondBalance)
            throws IOException, InterruptedException {
        assertThat(open(this.service, first, firstBalance).statusCode()).isEqualTo(201);
        assertThat(open(this.service, second, secondBalance).statusCode()).isEqualTo(201);
    }

    // [at -> scn~serve-money-trail-over-http.books-a-resent-transfer-once~1]
    @When("the clerk sends the transfer of {int} from {string} to {string} twice with the same identity")
    public void sendsTwice(final int amount, final String source, final String target)
            throws IOException, InterruptedException {
        this.transfer = UUID.randomUUID();
        for (int sent = 0; sent < 2; sent++) {
            this.answer = transfer(this.service, this.transfer, source, target, amount);
            this.answers.add(this.answer.statusCode());
        }
    }

    @Then("the service answers {int} both times")
    public void answersBothTimes(final int status) {
        assertThat(this.answers).as(this.answer.body()).containsExactly(status, status);
    }

    @And("it stores the transfer once, and {string} holds {int}")
    public void storesOnce(final String account, final int balance) throws IOException, InterruptedException {
        assertThat(get(this.service + "/transfers/" + this.transfer).get("stored").asInt()).isEqualTo(1);
        assertThat(get(this.service + "/accounts/" + account).get("balance").decimalValue())
                .isEqualByComparingTo(String.valueOf(balance));
    }

    // [at -> scn~serve-money-trail-over-http.refuses-a-transfer-at-release-one~1]
    @When("the clerk sends the transfer of {int} from {string} to {string}")
    public void sends(final int amount, final String source, final String target)
            throws IOException, InterruptedException {
        this.answer = transfer(this.service, UUID.randomUUID(), source, target, amount);
    }

    @Then("the service answers {int} naming {string}")
    public void answersNaming(final int status, final String code) {
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(status);
        assertThat(this.answer.body()).contains(code);
    }

    @And("release 1 keeps opening accounts")
    public void keepsOpening() {
        this.writing.set(true);
        final String releaseOne = this.service;
        this.opened = CompletableFuture.supplyAsync(() -> {
            final List<String> acknowledged = new ArrayList<>();
            for (int n = 1; this.writing.get() || acknowledged.isEmpty(); n++) {
                try {
                    if (open(releaseOne, "L-" + n, 1).statusCode() == 201) {
                        acknowledged.add("L-" + n);
                    }
                } catch (final IOException exception) {
                    throw new java.io.UncheckedIOException(exception);
                } catch (final InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return acknowledged;
                }
            }
            return acknowledged;
        });
    }

    // [at -> scn~serve-money-trail-over-http.starts-release-two-beside-release-one~1]
    @When("an instance of release {string} starts beside it")
    public void startsBeside(final String release) {
        this.releaseTwo = start(release);
    }

    @Then("the instance of release 2 answers release {string}")
    public void answersRelease(final String release) throws IOException, InterruptedException {
        assertThat(get(this.releaseTwo + "/release").get("release").asString()).isEqualTo(release);
    }

    @And("every account release 1 acknowledged is found")
    public void everyAccountFound() throws IOException, InterruptedException {
        this.writing.set(false);
        final List<String> acknowledged = this.opened.join();
        assertThat(acknowledged).as("the accounts release 1 opened during the migration").isNotEmpty();
        for (final String account : acknowledged) {
            assertThat(get(this.releaseTwo + "/accounts/" + account).get("balance").decimalValue())
                    .as("account " + account).isEqualByComparingTo("1");
        }
    }

    @And("release 2 books the transfer of {int} from {string} to {string} once")
    public void releaseTwoBooks(final int amount, final String source, final String target)
            throws IOException, InterruptedException {
        // Accounts of release 1, stored before their version existed: they count as saved once (ADR-35).
        final UUID booked = UUID.randomUUID();
        final HttpResponse<String> first = transfer(this.releaseTwo, booked, source, target, amount);
        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        transfer(this.releaseTwo, booked, source, target, amount);
        assertThat(get(this.releaseTwo + "/transfers/" + booked).get("stored").asInt()).isEqualTo(1);
    }

    private String start(final String release) {
        // Arguments of the application, in this JVM: they win over application.properties, as the deployment's do.
        final List<String> arguments = new ArrayList<>();
        Map.of("server.port", "0",
                "money-trail.release", release,
                "spring.datasource.url", this.schema.postgresqlUrl(),
                "spring.datasource.username", this.schema.schema(),
                "spring.datasource.password", this.schema.password(),
                "semantic-graph.schema", this.schema.schema(),
                "semantic-graph.graph", this.schema.graph()).forEach((name, value) -> arguments.add("--" + name + "="
                        + value));
        final ConfigurableApplicationContext instance = new SpringApplicationBuilder(MoneyTrailService.class)
                .run(arguments.toArray(String[]::new));
        this.instances.add(instance);
        return "http://localhost:" + ((WebServerApplicationContext) instance).getWebServer().getPort();
    }

    private static HttpResponse<String> open(final String service, final String account, final int balance)
            throws IOException, InterruptedException {
        return send("POST", service + "/accounts", "{\"accountNumber\": \"" + account + "\", \"balance\": " + balance
                + "}");
    }

    private static HttpResponse<String> transfer(final String service, final UUID transfer, final String source,
            final String target, final int amount) throws IOException, InterruptedException {
        return send("PUT", service + "/transfers/" + transfer, "{\"source\": \"" + source + "\", \"target\": \"" + target
                + "\", \"amount\": " + amount + "}");
    }

    private static JsonNode get(final String url) throws IOException, InterruptedException {
        final HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET " + url + ": " + response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static HttpResponse<String> send(final String method, final String url, final String body)
            throws IOException, InterruptedException {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
}

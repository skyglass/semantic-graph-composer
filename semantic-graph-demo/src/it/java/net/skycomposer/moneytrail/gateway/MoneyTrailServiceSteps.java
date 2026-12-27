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
    private String page;
    private final List<Integer> answers = new ArrayList<>();
    private UUID transfer;
    private final AtomicBoolean writing = new AtomicBoolean();
    private CompletableFuture<List<String>> opened;
    private JsonNode rebuilt;
    private JsonNode firstRebuild;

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
        this.service = start(release, false);
    }

    @Given("Money Trail's service of release {string} runs with its data tools on")
    public void runsWithDataTools(final String release) {
        this.service = start(release, true);
    }

    // [at -> scn~clean-up-and-rebuild-the-demo-data.rebuilds-the-sample-data~1]
    // [at -> scn~clean-up-and-rebuild-the-demo-data.rebuilds-accounts-only-at-release-one~1]
    @When("the presenter rebuilds the data")
    public void rebuilds() throws IOException, InterruptedException {
        this.answer = send("POST", this.service + "/demo-data", "{}");
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(200);
        this.rebuilt = JSON.readTree(this.answer.body());
    }

    // [at -> scn~clean-up-and-rebuild-the-demo-data.rebuilds-again-under-new-numbers~1]
    @And("the presenter rebuilt the data")
    public void rebuilt() throws IOException, InterruptedException {
        rebuilds();
        this.firstRebuild = this.rebuilt;
    }

    @Then("the service opened {int} accounts and booked {int} transfers")
    public void openedAndBooked(final int accounts, final int transfers) {
        assertThat(this.rebuilt.get("accountsOpened").asInt()).as(this.rebuilt.toString()).isEqualTo(accounts);
        assertThat(this.rebuilt.get("transfersBooked").asInt()).as(this.rebuilt.toString()).isEqualTo(transfers);
    }

    @And("the first sample account holds {int}")
    public void firstHolds(final int balance) throws IOException, InterruptedException {
        final String first = this.rebuilt.get("accounts").get(0).asString();
        assertThat(get(this.service + "/accounts/" + first).get("balance").decimalValue())
                .isEqualByComparingTo(String.valueOf(balance));
    }

    @And("the report {string} has rows")
    public void reportHasRows(final String report) throws IOException, InterruptedException {
        assertThat(get(this.service + "/reports/" + report).size()).isPositive();
    }

    @And("the report {string} has no rows")
    public void reportHasNoRows(final String report) throws IOException, InterruptedException {
        assertThat(get(this.service + "/reports/" + report).size()).isZero();
    }

    @And("no account of the first rebuild is found")
    public void noAccountOfTheFirstRebuild() throws IOException, InterruptedException {
        assertNoAccountOf(this.firstRebuild);
    }

    // [at -> scn~clean-up-and-rebuild-the-demo-data.cleans-up-the-data~1]
    // [at -> scn~clean-up-and-rebuild-the-demo-data.offers-no-tools-unless-turned-on~1]
    @When("the presenter cleans up the data")
    public void cleansUp() throws IOException, InterruptedException {
        this.answer = HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/demo-data")).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Then("no account of the rebuild is found")
    public void noAccountOfTheRebuild() throws IOException, InterruptedException {
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(200);
        assertNoAccountOf(this.firstRebuild);
    }

    @And("the service says its data tools are off, so the page shows none")
    public void toolsOff() throws IOException, InterruptedException {
        assertThat(get(this.service + "/demo-data").get("enabled").asBoolean()).isFalse();
        assertThat(page(this.service)).contains("id=\"data-tools\" hidden", "id=\"data-tools-toggle\" class=\"toggle\" hidden");
        assertThat(script(this.service)).contains("!answer.body.enabled");
    }

    // [at -> scn~clean-up-and-rebuild-the-demo-data.shows-the-tools-behind-a-toggle~1]
    @Then("the service says its data tools are on")
    public void toolsOn() throws IOException, InterruptedException {
        assertThat(get(this.service + "/demo-data").get("enabled").asBoolean()).isTrue();
    }

    @And("the page has the buttons {string} and {string} behind the toggle {string}")
    public void buttonsBehindToggle(final String cleanUp, final String rebuild, final String toggle)
            throws IOException, InterruptedException {
        assertThat(this.page).contains("id=\"" + cleanUp + "\"", "id=\"" + rebuild + "\"", "id=\"" + toggle + "\"");
        assertThat(script(this.service)).contains("'/demo-data'", "'" + toggle + "'", "'" + cleanUp + "'",
                "'" + rebuild + "'");
    }

    // [at -> scn~clean-up-and-rebuild-the-demo-data.refuses-a-rebuild-from-another-site~1]
    @When("a page of {string} sends a form-encoded rebuild")
    public void formRebuildFromElsewhere(final String origin) throws IOException, InterruptedException {
        this.answer = HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/demo-data"))
                .header("Origin", origin).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("rebuild=1")).build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertNoAccountOf(final JsonNode rebuild) throws IOException, InterruptedException {
        for (final JsonNode account : rebuild.get("accounts")) {
            assertThat(HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/accounts/" + account.asString()))
                    .GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).as(account.asString())
                    .isEqualTo(404);
        }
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
        this.releaseTwo = start(release, false);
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

    // [at -> scn~use-money-trail-in-the-browser.serves-the-page-on-the-services-endpoints~1]
    @When("the clerk opens the page")
    public void opensThePage() throws IOException, InterruptedException {
        this.page = page(this.service);
    }

    @Then("the page lets the clerk open an account, send a transfer, look up a balance, and read a report")
    public void pageHasEveryAction() {
        assertThat(this.page).contains("id=\"open-account\"", "id=\"send-transfer\"", "id=\"look-up-balance\"",
                "id=\"read-report\"");
    }

    @And("every action of the page calls an endpoint of the service")
    public void actionsCallTheService() throws IOException, InterruptedException {
        assertThat(script(this.service)).contains("'/release'", "'/accounts'", "'/accounts/'", "'/transfers/'",
                "'/reports/'");
    }

    // [at -> scn~use-money-trail-in-the-browser.shows-a-transfer-pending-until-it-is-booked~1]
    @When("the clerk asks for a transfer the bank does not store yet")
    public void asksForATransferNotStored() {
        this.transfer = UUID.randomUUID();
    }

    @Then("the service answers that it stores it {int} times, which the page shows as pending")
    public void storedNotYet(final int times) throws IOException, InterruptedException {
        assertThat(get(this.service + "/transfers/" + this.transfer).get("stored").asInt()).isEqualTo(times);
        assertThat(script(this.service)).contains("Pending");
    }

    @And("once the clerk sent it, the service answers that it stores it once, which the page shows as booked")
    public void storedOnceSent() throws IOException, InterruptedException {
        final HttpResponse<String> sent = transfer(this.service, this.transfer, "MT-31", "MT-32", 30);
        assertThat(sent.statusCode()).as(sent.body()).isIn(200, 202);
        assertThat(get(this.service + "/transfers/" + this.transfer).get("stored").asInt()).isEqualTo(1);
        assertThat(script(this.service)).contains("Booked");
    }

    // [at -> scn~use-money-trail-in-the-browser.shows-the-reason-of-a-refused-transfer~1]
    @And("the page shows the reason of a refusal")
    public void pageShowsTheReason() throws IOException, InterruptedException {
        assertThat(script(this.service)).contains("Refused", ".detail", ".refusal");
    }

    // [at -> scn~use-money-trail-in-the-browser.names-the-release-that-answered~1]
    @Then("the page of each instance names the release it answers: {string} and {string}")
    public void eachPageNamesItsRelease(final String first, final String second)
            throws IOException, InterruptedException {
        for (final String instance : List.of(this.service, this.releaseTwo)) {
            assertThat(page(instance)).contains("id=\"release\"");
        }
        assertThat(script(this.service)).contains("'/release'");
        assertThat(get(this.service + "/release").get("release").asString()).isEqualTo(first);
        assertThat(get(this.releaseTwo + "/release").get("release").asString()).isEqualTo(second);
    }

    // [at -> scn~use-money-trail-in-the-browser.answers-the-reports-come-with-release-two~1]
    @When("the clerk reads the report {string}")
    public void readsTheReport(final String report) throws IOException, InterruptedException {
        this.answer = HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/reports/" + report)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // [at -> scn~use-money-trail-in-the-browser.refuses-a-write-from-another-site~1]
    @When("a page of {string} sends a form-encoded account {string}")
    public void formFromElsewhere(final String origin, final String account) throws IOException, InterruptedException {
        this.answer = HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/accounts"))
                .header("Origin", origin).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("accountNumber=" + account + "&balance=1")).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Then("the service answers {int}")
    public void answers(final int status) {
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(status);
    }

    @And("it does not allow {string} to send a write")
    public void doesNotAllow(final String origin) throws IOException, InterruptedException {
        // The browser asks first for a JSON write from another site, and sends it only when the answer allows it.
        final HttpResponse<String> asked = HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/accounts"))
                .header("Origin", origin).header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(asked.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    @And("the bank has no account {string}")
    public void hasNoAccount(final String account) throws IOException, InterruptedException {
        assertThat(HTTP.send(HttpRequest.newBuilder(URI.create(this.service + "/accounts/" + account)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(404);
    }

    private static String page(final String service) throws IOException, InterruptedException {
        final HttpResponse<String> page = HTTP.send(HttpRequest.newBuilder(URI.create(service + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type)
                .startsWith("text/html"));
        return page.body();
    }

    private static String script(final String service) throws IOException, InterruptedException {
        final HttpResponse<String> script = HTTP.send(HttpRequest.newBuilder(URI.create(service + "/money-trail.js"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(script.statusCode()).isEqualTo(200);
        return script.body();
    }

    private String start(final String release, final boolean demoData) {
        // Arguments of the application, in this JVM: they win over application.properties, as the deployment's do.
        final List<String> arguments = new ArrayList<>();
        Map.of("server.port", "0",
                "money-trail.release", release,
                "money-trail.demo-data", String.valueOf(demoData),
                "spring.datasource.url", MoneyTrailConnection.url(this.schema),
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

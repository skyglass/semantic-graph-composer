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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import net.skycomposer.moneytrail.service.MoneyTrailService;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Money Trail's service through a real gateway: an instance of release 1 opens accounts and refuses transfers, whose
 * release has no version to key them with (E-SGR-SPR-14); an instance of release 2 starts beside it, applies release
 * 2's migration while the instance of release 1 keeps opening accounts, and books transfers between the accounts of
 * release 1, a resent one once
 * (deploy-the-demo-and-its-gateways-through-a-safe-pipeline).
 */
@SemanticGraphTest(schema = "money_trail_service")
class MoneyTrailServiceIT {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String TRANSFER = "{\"source\": \"S-1\", \"target\": \"S-2\", \"amount\": 30}";
    private static volatile String lastAnswer = "";

    @Test
    void serveReleaseOneThenReleaseTwoWhileReleaseOneKeepsBooking(final TestSchema shared) throws Exception {
        // A schema of its own: the class's schema may be at release 2 already.
        final TestSchema schema = shared.environment().isolated("money_trail_service");
        try (ConfigurableApplicationContext releaseOne = start(schema, "1")) {
            final String one = url(releaseOne);
            assertThat(get(one + "/release").get("release").asString()).isEqualTo("1");
            assertThat(open(one, "S-1", 100)).as(() -> lastAnswer).isEqualTo(201);
            assertThat(open(one, "S-2", 0)).as(() -> lastAnswer).isEqualTo(201);
            assertThat(send("PUT", one + "/transfers/" + UUID.randomUUID(), TRANSFER)).as(() -> lastAnswer)
                    .isEqualTo(409);
            assertThat(lastAnswer).contains("E-SGR-SPR-14");

            final AtomicBoolean writing = new AtomicBoolean(true);
            final ExecutorService load = Executors.newSingleThreadExecutor();
            try {
                final Future<List<String>> opened = load.submit(() -> keepOpening(one, writing));
                try (ConfigurableApplicationContext releaseTwo = start(schema, "2")) {
                    final String two = url(releaseTwo);
                    assertThat(get(two + "/release").get("release").asString()).isEqualTo("2");
                    // Accounts opened at release 1, before their version existed: they count as saved once.
                    final UUID transfer = UUID.randomUUID();
                    assertThat(send("PUT", two + "/transfers/" + transfer, TRANSFER)).as(() -> lastAnswer)
                            .isEqualTo(200);
                    send("PUT", two + "/transfers/" + transfer, TRANSFER);
                    assertThat(get(two + "/transfers/" + transfer).get("stored").asInt()).as("a resent transfer")
                            .isEqualTo(1);
                    assertThat(get(two + "/accounts/S-1").get("balance").decimalValue()).isEqualByComparingTo("70");
                    assertThat(send("PUT", two + "/transfers/" + UUID.randomUUID(),
                            "{\"source\": \"S-1\", \"target\": \"NONE\", \"amount\": 1}")).isEqualTo(404);
                    writing.set(false);
                    final List<String> acknowledged = opened.get();
                    assertThat(acknowledged).as("the accounts release 1 opened during the rollout").isNotEmpty();
                    for (final String account : acknowledged) {
                        assertThat(get(two + "/accounts/" + account).get("balance").decimalValue())
                                .as("account " + account).isEqualByComparingTo("1");
                    }
                }
            } finally {
                writing.set(false);
                load.shutdownNow();
            }
        }
    }

    /** Opens accounts until told to stop; returns the acknowledged ones. */
    private static List<String> keepOpening(final String service, final AtomicBoolean writing) throws Exception {
        final List<String> acknowledged = new ArrayList<>();
        for (int n = 1; writing.get() || acknowledged.isEmpty(); n++) {
            if (open(service, "L-" + n, 1) == 201) {
                acknowledged.add("L-" + n);
            }
        }
        return acknowledged;
    }

    private static int open(final String service, final String account, final int balance)
            throws IOException, InterruptedException {
        return send("POST", service + "/accounts", "{\"accountNumber\": \"" + account + "\", \"balance\": " + balance
                + "}");
    }

    private static ConfigurableApplicationContext start(final TestSchema schema, final String release) {
        // Arguments of the application, in this JVM: they win over application.properties, as the deployment's do.
        final List<String> arguments = new ArrayList<>();
        Map.of("server.port", "0",
                "money-trail.release", release,
                "spring.datasource.url", schema.postgresqlUrl(),
                "spring.datasource.username", schema.schema(),
                "spring.datasource.password", schema.password(),
                "semantic-graph.schema", schema.schema(),
                "semantic-graph.graph", schema.graph()).forEach((name, value) -> arguments.add("--" + name + "=" + value));
        return new SpringApplicationBuilder(MoneyTrailService.class).run(arguments.toArray(String[]::new));
    }

    private static String url(final ConfigurableApplicationContext service) {
        return "http://localhost:" + ((WebServerApplicationContext) service).getWebServer().getPort();
    }

    private static JsonNode get(final String url) throws IOException, InterruptedException {
        final HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET " + url + ": " + response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static int send(final String method, final String url, final String body)
            throws IOException, InterruptedException {
        final HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
        lastAnswer = method + " " + url + " answered " + response.statusCode() + ": " + response.body();
        return response.statusCode();
    }
}

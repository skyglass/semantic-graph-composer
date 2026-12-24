package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariDataSource;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.GatewayClientProperties;
import net.skycomposer.semanticgraph.spring.SemanticGraphGatewayAutoConfiguration;
import net.skycomposer.semanticgraph.spring.WorkspaceTokenSupplier;
import net.skycomposer.semanticgraph.workspaces.WorkspaceClient;

/**
 * The glue of {@code workspace-application}: a workspace's application with the library's pool of token logins, its
 * token endpoint reached through a proxy the scenario can stop and count.
 */
public class WorkspaceApplicationSteps {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private final List<Throwable> failures = new ArrayList<>();
    private final AtomicInteger asked = new AtomicInteger();
    private HttpServer proxy;
    private WorkspaceClient client;
    private WorkspaceTokenSupplier tokens;
    private HikariDataSource pool;
    private Connection open;
    private Throwable refusal;
    private int statements;

    @Given("the workspace {string} whose client's tokens last {int} seconds")
    public void shortTokens(final String slug, final int seconds) {
        provision(slug);
        WorkspaceWorld.get().keycloak.changeClient(this.client.clientId(), Map.of("attributes", Map.of(
                "access.token.lifespan", String.valueOf(seconds))));
    }

    @Given("the workspace {string} whose client is disabled in Keycloak")
    public void disabledClient(final String slug) {
        provision(slug);
        WorkspaceWorld.get().keycloak.changeClient(this.client.clientId(), Map.of("enabled", false));
    }

    @Given("the application of the workspace {string} has an open connection")
    public void openConnection(final String slug) throws SQLException {
        shortTokens(slug, 60);
        this.pool = pool(null);
        this.open = this.pool.getConnection();
        run(this.open);
    }

    @When("its application runs a statement every {int} seconds for {int} seconds")
    public void runsStatements(final int every, final int during) throws InterruptedException {
        this.pool = pool(null);
        final long end = System.nanoTime() + Duration.ofSeconds(during).toNanos();
        while (System.nanoTime() < end) {
            try (Connection connection = this.pool.getConnection()) {
                run(connection);
            } catch (final SQLException | RuntimeException failure) {
                this.failures.add(failure);
            }
            Thread.sleep(Duration.ofSeconds(every));
        }
    }

    @When("its application opens a new connection twice")
    public void opensTwice() {
        this.tokens = tokens();
        final GatewayClientProperties properties = properties(Duration.ofSeconds(45));
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                this.pool = SemanticGraphGatewayAutoConfiguration.pool(properties, this.tokens);
                this.pool.getConnection().close();
            } catch (final SQLException | RuntimeException refused) {
                this.refusal = refused;
            }
        }
    }

    @When("the token endpoint stops answering until the kept token must be renewed")
    public void theEndpointStops() throws InterruptedException {
        this.proxy.stop(0);
        Thread.sleep(Duration.ofSeconds(46));
    }

    @When("its application starts with a pool lifetime of {int} hours")
    public void startsWithALongLifetime(final int hours) {
        try {
            this.pool = SemanticGraphGatewayAutoConfiguration.pool(properties(Duration.ofHours(hours)), tokens());
        } catch (final RuntimeException refused) {
            this.refusal = refused;
        }
    }

    // [at -> scn~workspaces.workspace-application-keep-running-statements-across-two-token-lifetimes~1]
    @Then("no statement fails")
    public void noStatementFails() {
        assertThat(this.failures).isEmpty();
        assertThat(this.statements).isGreaterThanOrEqualTo(25);
    }

    @Then("its pool retired every connection before its token expired")
    public void retiredBeforeExpiry() {
        assertThat(this.pool.getMaxLifetime()).isEqualTo(Duration.ofSeconds(45).toMillis());
        // 150 seconds of 60-second tokens: a new token at least for each lifetime, and no session ended under a statement
        assertThat(this.tokens.fetches()).isGreaterThanOrEqualTo(3);
    }

    // [at -> scn~workspaces.workspace-application-refuse-a-disabled-clients-application-with-its-next-step~1]
    @Then("the connection is refused with {string}, SQLSTATE {string}, and the next step {string}")
    public void refusedWithNextStep(final String code, final String state, final String step) {
        final SQLException refused = sqlException(this.refusal);
        assertThat(refused.getSQLState()).isEqualTo(state);
        final SemanticGraphException cause = (SemanticGraphException) refused.getCause();
        assertThat(cause.code()).isEqualTo(code);
        assertThat(cause.nextStep()).map(Enum::name).contains(step);
    }

    @Then("the token endpoint was asked once")
    public void askedOnce() {
        assertThat(this.asked).hasValue(1);
    }

    // [at -> scn~workspaces.workspace-application-keep-open-connections-while-the-token-endpoint-does-not-answer~1]
    @Then("the open connection still runs a statement")
    public void theOpenConnectionRuns() throws SQLException {
        run(this.open);
    }

    @Then("a new connection fails with {string} and SQLSTATE {string}, naming the client {string}")
    public void aNewConnectionFails(final String code, final String state, final String clientId) {
        // a new login, not an idle connection the pool still keeps
        try (Connection connection = this.pool.getDataSource().getConnection()) {
            throw new AssertionError("A new connection opened without the token endpoint: " + connection);
        } catch (final SQLException refused) {
            final SQLException cause = sqlException(refused);
            assertThat(cause.getSQLState()).isEqualTo(state);
            assertThat(cause.getMessage()).contains(code).contains(clientId);
        }
    }

    // [at -> scn~workspaces.workspace-application-refuse-a-pool-lifetime-longer-than-the-tokens~1]
    @Then("it does not start, with {string}")
    public void doesNotStart(final String code) {
        assertThat(this.refusal).isInstanceOf(SemanticGraphException.class);
        assertThat(((SemanticGraphException) this.refusal).code()).isEqualTo(code);
        assertThat(this.pool).isNull();
    }

    /** Closes the application's connections and the proxy. */
    @After("@workspace-application or not @workspace-application")
    public void close() throws SQLException {
        if (this.open != null) {
            this.open.close();
        }
        if (this.pool != null) {
            this.pool.close();
        }
        if (this.proxy != null) {
            this.proxy.stop(0);
        }
    }

    private void provision(final String slug) {
        WorkspaceProvisionerSteps.provision(slug);
        this.client = WorkspaceProvisionerSteps.keptClient("ws-" + slug);
        this.proxy = proxy();
    }

    private HikariDataSource pool(final Duration lifetime) {
        this.tokens = tokens();
        return SemanticGraphGatewayAutoConfiguration.pool(properties(lifetime), this.tokens);
    }

    private WorkspaceTokenSupplier tokens() {
        return new WorkspaceTokenSupplier(HTTP, Clock.systemUTC(), "http://127.0.0.1:" + this.proxy.getAddress()
                .getPort() + "/token", this.client.clientId(), this.client.clientSecret());
    }

    private GatewayClientProperties properties(final Duration lifetime) {
        return new GatewayClientProperties(WorkspaceWorld.get().gateway.jdbcUrl(), this.client.role(), this.client
                .clientId(), this.client.clientSecret(), "unused", 2, lifetime);
    }

    private void run(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeQuery("SELECT 1").close();
            this.statements++;
        }
    }

    /** The realm's token endpoint through a local proxy, which counts its requests and can stop answering. */
    private HttpServer proxy() {
        try {
            final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            final URI target = URI.create(WorkspaceWorld.get().keycloak.realm() + "/protocol/openid-connect/token");
            server.createContext("/token", exchange -> {
                this.asked.incrementAndGet();
                try {
                    final HttpResponse<byte[]> answer = HTTP.send(HttpRequest.newBuilder(target).header(
                            "Authorization", exchange.getRequestHeaders().getFirst("Authorization")).header(
                                    "Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest
                                            .BodyPublishers.ofByteArray(exchange.getRequestBody().readAllBytes()))
                            .build(), HttpResponse.BodyHandlers.ofByteArray());
                    exchange.sendResponseHeaders(answer.statusCode(), answer.body().length);
                    exchange.getResponseBody().write(answer.body());
                } catch (final InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    exchange.sendResponseHeaders(502, -1);
                } finally {
                    exchange.close();
                }
            });
            server.start();
            return server;
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static SQLException sqlException(final Throwable thrown) {
        Throwable current = thrown;
        while (current != null && !(current instanceof SQLException sql && sql.getSQLState() != null)) {
            current = current.getCause();
        }
        assertThat(current).as(String.valueOf(thrown)).isInstanceOf(SQLException.class);
        return (SQLException) current;
    }
}
